package vn.vinhnq.careflow.care;

import java.sql.Timestamp;
import java.time.Instant;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Writes messages to the outbox. Called inside the business transaction that causes them. */
@Component
public class Outbox {

    private final JdbcClient jdbc;

    public Outbox(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Returns false when a message with the same dedupe key already exists. A null sendAfter
     * means now by the database clock, so app and database clock skew cannot delay it.
     */
    public boolean enqueue(String dedupeKey, Channel channel, String recipient, String template,
                           String body, Instant sendAfter) {
        int inserted = jdbc.sql("""
                        INSERT INTO outbox_messages (dedupe_key, channel, recipient, template, body, send_after)
                        VALUES (:key, :channel, :recipient, :template, :body, coalesce(:sendAfter, now()))
                        ON CONFLICT (dedupe_key) DO NOTHING
                        """)
                .param("key", dedupeKey)
                .param("channel", channel.name())
                .param("recipient", recipient)
                .param("template", template)
                .param("body", body)
                .param("sendAfter", sendAfter == null ? null : Timestamp.from(sendAfter))
                .update();
        return inserted == 1;
    }

    /** Cancels messages that have not been sent yet, e.g. reminders of a cancelled appointment. */
    public int cancelPending(String dedupeKeyPrefix) {
        return jdbc.sql("""
                        UPDATE outbox_messages SET status = 'CANCELLED'
                        WHERE status = 'PENDING' AND dedupe_key LIKE :prefix
                        """)
                .param("prefix", dedupeKeyPrefix + "%")
                .update();
    }
}
