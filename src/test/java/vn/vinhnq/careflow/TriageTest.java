package vn.vinhnq.careflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import vn.vinhnq.careflow.lead.LeadIntake;
import vn.vinhnq.careflow.lead.LeadService;
import vn.vinhnq.careflow.triage.LeadTriage;
import vn.vinhnq.careflow.triage.RuleLeadTriage;
import vn.vinhnq.careflow.triage.TriageWorker;

class TriageTest extends IntegrationTest {

    @Autowired
    LeadService leads;
    @Autowired
    TriageWorker worker;
    @Autowired
    TransactionTemplate tx;

    private long lead(String event, String message) {
        return leads.receive(new LeadIntake(event, "Lan", "0911111111", "Trị mụn", null, "facebook", null, null,
                message, null)).leadId();
    }

    @Test
    void rulesReadVietnameseWithOrWithoutAccents() {
        RuleLeadTriage rules = new RuleLeadTriage();
        assertThat(rules.triage(null, "Cho em đặt lịch gấp").priority()).isEqualTo(LeadTriage.Priority.HOT);
        assertThat(rules.triage(null, "cho em dat lich gap").priority()).isEqualTo(LeadTriage.Priority.HOT);
        assertThat(rules.triage(null, "em chỉ tham khảo thôi").priority()).isEqualTo(LeadTriage.Priority.COLD);
        assertThat(rules.triage("Dịch vụ khác", "da em bị nám").service()).isEqualTo("Trị nám");
        assertThat(rules.triage("Trị mụn", null).priority()).isEqualTo(LeadTriage.Priority.WARM);
    }

    @Test
    void newLeadsAreTriagedAndHotOnesLeadTheQueue() {
        long cold = lead("a", "em tham khảo thôi");
        long warm = lead("b", "bên mình có trị mụn không");
        long hot = lead("c", "cho em đặt lịch chiều nay");

        assertThat(count("SELECT count(*) FROM leads WHERE triage_status = 'PENDING'")).isEqualTo(3);
        worker.runOnce();
        assertThat(count("SELECT count(*) FROM leads WHERE triage_status = 'DONE'")).isEqualTo(3);

        List<Long> queue = leads.queue(10).stream().map(LeadService.LeadRow::id).toList();
        assertThat(queue).containsExactly(hot, warm, cold);
    }

    @Test
    void afterThreeFailedAiCallsTheRulesDecide() {
        lead("a", "cho em đặt lịch gấp");
        AtomicInteger calls = new AtomicInteger();
        LeadTriage failing = (service, message) -> {
            calls.incrementAndGet();
            throw new IllegalStateException("AI is down");
        };
        TriageWorker flaky = new TriageWorker(jdbc, tx, failing);

        for (int i = 0; i < 3; i++) {
            flaky.runOnce();
        }

        assertThat(calls.get()).isEqualTo(3);
        assertThat(jdbc.sql("SELECT triage_status || ':' || priority FROM leads").query(String.class).single())
                .isEqualTo("DONE:HOT");
    }
}
