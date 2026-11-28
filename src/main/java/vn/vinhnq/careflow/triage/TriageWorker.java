package vn.vinhnq.careflow.triage;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Triages new leads in the background, so the webhook answers the sender at once and a slow
 * or failing AI call never loses a lead. Same claim-with-lease pattern as the outbox worker:
 * the AI call runs outside any transaction, and a lead stuck in RUNNING is retried after the
 * lease. After 3 failed AI calls the keyword rules decide instead.
 */
@Component
public class TriageWorker {

    private static final Logger log = LoggerFactory.getLogger(TriageWorker.class);
    private static final int MAX_ATTEMPTS = 3;

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final LeadTriage triage;
    private final RuleLeadTriage fallback = new RuleLeadTriage();

    public TriageWorker(JdbcClient jdbc, TransactionTemplate tx, LeadTriage triage) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.triage = triage;
    }

    private record Pending(long id, String service, String message, int attempts) {
    }

    public int runOnce() {
        List<Pending> batch = tx.execute(status -> jdbc.sql("""
                        UPDATE leads
                        SET triage_status = 'RUNNING', triage_attempts = triage_attempts + 1,
                            triage_locked_until = now() + interval '2 minutes'
                        WHERE id IN (
                            SELECT id FROM leads
                            WHERE triage_status = 'PENDING'
                               OR (triage_status = 'RUNNING' AND triage_locked_until < now())
                            ORDER BY created_at
                            LIMIT 10
                            FOR UPDATE SKIP LOCKED)
                        RETURNING id, service, message, triage_attempts
                        """)
                .query((rs, i) -> new Pending(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4)))
                .list());

        for (Pending lead : batch) {
            try {
                save(lead.id(), triage.triage(lead.service(), lead.message()));
            } catch (RuntimeException e) {
                log.warn("Triage of lead {} failed (attempt {}): {}", lead.id(), lead.attempts(), e.getMessage());
                if (lead.attempts() >= MAX_ATTEMPTS) {
                    save(lead.id(), fallback.triage(lead.service(), lead.message()));
                } else {
                    jdbc.sql("UPDATE leads SET triage_status = 'PENDING', triage_locked_until = NULL WHERE id = :id")
                            .param("id", lead.id())
                            .update();
                }
            }
        }
        return batch.size();
    }

    private void save(long leadId, LeadTriage.Result result) {
        jdbc.sql("""
                        UPDATE leads
                        SET priority = :priority, ai_service = :service, ai_summary = :summary,
                            triage_status = 'DONE', triage_locked_until = NULL
                        WHERE id = :id
                        """)
                .param("priority", result.priority().name())
                .param("service", result.service())
                .param("summary", result.summary())
                .param("id", leadId)
                .update();
    }
}
