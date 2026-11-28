package vn.vinhnq.careflow.lead;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import vn.vinhnq.careflow.care.Channel;
import vn.vinhnq.careflow.care.Outbox;
import vn.vinhnq.careflow.common.CareflowProperties;
import vn.vinhnq.careflow.common.JobLock;

/**
 * Finds leads nobody has called within the SLA and alerts the assigned consultant.
 * Each lead is alerted once: sla_alerted_at is set in the same UPDATE that selects it.
 */
@Component
public class SlaMonitor {

    private final JdbcClient jdbc;
    private final JobLock lock;
    private final Outbox outbox;
    private final CareflowProperties props;

    public SlaMonitor(JdbcClient jdbc, JobLock lock, Outbox outbox, CareflowProperties props) {
        this.jdbc = jdbc;
        this.lock = lock;
        this.outbox = outbox;
        this.props = props;
    }

    @Transactional
    public int runOnce() {
        if (!lock.tryLock("lead-sla")) {
            return 0;
        }
        record Overdue(long leadId, String name, String consultantPhone) {
        }
        var overdue = jdbc.sql("""
                        WITH due AS (
                            UPDATE leads SET sla_alerted_at = now()
                            WHERE status = 'NEW' AND sla_alerted_at IS NULL
                              AND created_at < now() - make_interval(mins => :minutes)
                            RETURNING id, full_name, consultant_id)
                        SELECT due.id, due.full_name, c.phone
                        FROM due LEFT JOIN consultants c ON c.id = due.consultant_id
                        """)
                .param("minutes", props.slaMinutes())
                .query((rs, i) -> new Overdue(rs.getLong(1), rs.getString(2), rs.getString(3)))
                .list();

        for (Overdue o : overdue) {
            String message = "Lead #" + o.leadId() + " (" + o.name() + ") chưa được gọi sau "
                    + props.slaMinutes() + " phút.";
            jdbc.sql("INSERT INTO alerts (lead_id, kind, message) VALUES (:leadId, 'SLA_BREACH', :message)")
                    .param("leadId", o.leadId())
                    .param("message", message)
                    .update();
            if (o.consultantPhone() != null) {
                outbox.enqueue("lead:" + o.leadId() + ":sla", Channel.ZALO_OA, o.consultantPhone(),
                        "LEAD_SLA_BREACH", message, null);
            }
        }
        return overdue.size();
    }
}
