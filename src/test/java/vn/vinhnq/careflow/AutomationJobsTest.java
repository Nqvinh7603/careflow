package vn.vinhnq.careflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import vn.vinhnq.careflow.care.AppointmentService;
import vn.vinhnq.careflow.care.OutboxWorker;
import vn.vinhnq.careflow.care.ReactivationJob;
import vn.vinhnq.careflow.lead.LeadIntake;
import vn.vinhnq.careflow.lead.LeadService;
import vn.vinhnq.careflow.lead.SlaMonitor;

class AutomationJobsTest extends IntegrationTest {

    @Autowired
    LeadService leads;
    @Autowired
    SlaMonitor sla;
    @Autowired
    OutboxWorker worker;
    @Autowired
    AppointmentService appointments;
    @Autowired
    ReactivationJob reactivation;

    private long newLead(String phone) {
        return leads.receive(new LeadIntake("evt-" + phone, "Lan", phone, "Trị mụn", null, "facebook", null, null, null, null))
                .leadId();
    }

    private void ageLead(long id, int minutes) {
        jdbc.sql("UPDATE leads SET created_at = now() - make_interval(mins => :m) WHERE id = :id")
                .param("m", minutes).param("id", id).update();
    }

    @Test
    void alertsOnceWhenALeadWaitsPastTheSla() {
        long late = newLead("0911111111");
        long fresh = newLead("0922222222");
        long called = newLead("0933333333");
        ageLead(late, 20);
        ageLead(called, 20);
        leads.markContacted(called);

        assertThat(sla.runOnce()).isEqualTo(1);
        assertThat(sla.runOnce()).isZero();

        assertThat(jdbc.sql("SELECT lead_id FROM alerts").query(Long.class).list()).containsExactly(late);
        assertThat(count("SELECT count(*) FROM outbox_messages WHERE template = 'LEAD_SLA_BREACH'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM leads WHERE id = " + fresh + " AND sla_alerted_at IS NULL")).isEqualTo(1);
    }

    @Test
    void sendsDueMessagesAndRetriesFailuresThenFallsBackToSms() {
        newLead("0911111111");          // ZNS works
        newLead("0922222229");          // ends with 9: the fake ZNS sender rejects it

        worker.runOnce();
        assertThat(count("SELECT count(*) FROM outbox_messages WHERE status = 'SENT'")).isEqualTo(3);
        assertThat(jdbc.sql("SELECT status FROM outbox_messages WHERE recipient = '0922222229'")
                .query(String.class).single()).isEqualTo("PENDING");

        // Pretend the back-off has passed, twice more.
        for (int i = 0; i < 2; i++) {
            jdbc.sql("UPDATE outbox_messages SET send_after = now() WHERE status = 'PENDING'").update();
            worker.runOnce();
        }
        assertThat(jdbc.sql("SELECT status FROM outbox_messages WHERE recipient = '0922222229' AND channel = 'ZNS'")
                .query(String.class).single()).isEqualTo("FAILED");

        worker.runOnce();
        assertThat(jdbc.sql("""
                        SELECT status FROM outbox_messages WHERE recipient = '0922222229' AND channel = 'SMS'
                        """)
                .query(String.class).single()).isEqualTo("SENT");
    }

    @Test
    void picksUpMessagesLeftBehindByACrashedWorker() {
        newLead("0911111111");
        jdbc.sql("UPDATE outbox_messages SET status = 'SENDING', attempts = 1, locked_until = now() - interval '1 minute'")
                .update();

        worker.runOnce();

        assertThat(count("SELECT count(*) FROM outbox_messages WHERE status = 'SENT'")).isEqualTo(2);
    }

    @Test
    void bookingSchedulesRemindersAndCancellingRemovesThem() {
        long lead = newLead("0911111111");
        long appt = appointments.book(lead, Instant.now().plus(Duration.ofDays(3)));

        List<String> templates = jdbc.sql("""
                        SELECT template FROM outbox_messages WHERE dedupe_key LIKE 'appt:%' ORDER BY send_after
                        """)
                .query(String.class).list();
        assertThat(templates).containsExactly("APPOINTMENT_CONFIRMED", "APPOINTMENT_REMINDER", "APPOINTMENT_REMINDER");

        appointments.updateStatus(appt, AppointmentService.Status.CANCELLED, 0);
        assertThat(count("SELECT count(*) FROM outbox_messages WHERE dedupe_key LIKE 'appt:%' AND status = 'PENDING'"))
                .isZero();
    }

    @Test
    void aBookingTomorrowMorningSkipsTheReminderThatIsAlreadyPast() {
        long lead = newLead("0911111111");
        appointments.book(lead, Instant.now().plus(Duration.ofHours(5)));

        assertThat(jdbc.sql("SELECT dedupe_key FROM outbox_messages WHERE dedupe_key LIKE 'appt:%' ORDER BY id")
                .query(String.class).list())
                .containsExactly("appt:1:confirm", "appt:1:remind-2h");
    }

    @Test
    void finishingATreatmentQueuesAftercareAndASurvey() {
        long lead = newLead("0911111111");
        long appt = appointments.book(lead, Instant.now().plus(Duration.ofDays(1)));

        appointments.updateStatus(appt, AppointmentService.Status.DONE, 1_500_000);

        assertThat(jdbc.sql("SELECT template FROM outbox_messages WHERE dedupe_key LIKE 'appt:%:care%' OR dedupe_key LIKE 'appt:%:survey%' ORDER BY send_after")
                .query(String.class).list()).containsExactly("AFTERCARE", "SURVEY");
        assertThatThrownBy(() -> appointments.updateStatus(appt, AppointmentService.Status.NO_SHOW, 0))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void finishingATreatmentRequiresRevenue() {
        long lead = newLead("0911111111");
        long appt = appointments.book(lead, Instant.now().plus(Duration.ofDays(1)));

        assertThatThrownBy(() -> appointments.updateStatus(appt, AppointmentService.Status.DONE, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void invitesBackCustomersAfterNinetyDaysOncePerMonth() {
        long old = newLead("0911111111");
        long recent = newLead("0922222222");
        jdbc.sql("""
                INSERT INTO appointments (lead_id, scheduled_at, status, revenue) VALUES
                    (:old, now() - interval '120 days', 'DONE', 1000000),
                    (:recent, now() - interval '20 days', 'DONE', 1000000)
                """).param("old", old).param("recent", recent).update();

        assertThat(reactivation.runOnce()).isEqualTo(1);
        assertThat(reactivation.runOnce()).isZero();
        assertThat(count("SELECT count(*) FROM outbox_messages WHERE template = 'REACTIVATION'")).isEqualTo(1);
    }
}
