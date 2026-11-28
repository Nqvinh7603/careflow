package vn.vinhnq.careflow.care;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import vn.vinhnq.careflow.common.CareflowProperties;

/**
 * Sends due outbox messages. Several instances can run this at once: each claims its own
 * batch with FOR UPDATE SKIP LOCKED. A claimed row carries a lease (locked_until), so rows
 * left in SENDING by a crashed instance are picked up again once the lease expires.
 */
@Component
public class OutboxWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxWorker.class);
    private static final Duration LEASE = Duration.ofMinutes(2);
    private static final List<Duration> BACKOFF = List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final Outbox outbox;
    private final Map<Channel, MessageSender> senders;
    private final CareflowProperties props;

    public OutboxWorker(JdbcClient jdbc, TransactionTemplate tx, Outbox outbox,
                        List<MessageSender> senders, CareflowProperties props) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.outbox = outbox;
        this.senders = senders.stream().collect(Collectors.toMap(MessageSender::channel, Function.identity()));
        this.props = props;
    }

    /** Claims one batch and sends it. Returns the number of messages processed. */
    public int runOnce() {
        List<OutboxMessage> batch = claim();
        for (OutboxMessage message : batch) {
            send(message);
        }
        return batch.size();
    }

    private List<OutboxMessage> claim() {
        return tx.execute(status -> jdbc.sql("""
                        UPDATE outbox_messages
                        SET status = 'SENDING',
                            attempts = attempts + 1,
                            locked_until = now() + make_interval(secs => :leaseSeconds)
                        WHERE id IN (
                            SELECT id FROM outbox_messages
                            WHERE (status = 'PENDING' AND send_after <= now())
                               OR (status = 'SENDING' AND locked_until < now())
                            ORDER BY send_after
                            LIMIT :limit
                            FOR UPDATE SKIP LOCKED)
                        RETURNING id, dedupe_key, channel, recipient, template, body, attempts
                        """)
                .param("leaseSeconds", LEASE.toSeconds())
                .param("limit", props.outbox().batchSize())
                .query((rs, i) -> new OutboxMessage(
                        rs.getLong("id"),
                        rs.getString("dedupe_key"),
                        Channel.valueOf(rs.getString("channel")),
                        rs.getString("recipient"),
                        rs.getString("template"),
                        rs.getString("body"),
                        rs.getInt("attempts")))
                .list());
    }

    private void send(OutboxMessage message) {
        try {
            senders.get(message.channel()).send(message);
            jdbc.sql("""
                            UPDATE outbox_messages
                            SET status = 'SENT', sent_at = now(), locked_until = NULL, last_error = NULL
                            WHERE id = :id
                            """)
                    .param("id", message.id())
                    .update();
        } catch (RuntimeException e) {
            fail(message, e.getMessage());
        }
    }

    private void fail(OutboxMessage message, String error) {
        if (message.attempts() < props.outbox().maxAttempts()) {
            Duration wait = BACKOFF.get(Math.min(message.attempts() - 1, BACKOFF.size() - 1));
            jdbc.sql("""
                            UPDATE outbox_messages
                            SET status = 'PENDING', send_after = now() + make_interval(secs => :wait),
                                locked_until = NULL, last_error = :error
                            WHERE id = :id
                            """)
                    .param("wait", wait.toSeconds())
                    .param("error", error)
                    .param("id", message.id())
                    .update();
            return;
        }

        tx.executeWithoutResult(status -> {
            jdbc.sql("""
                            UPDATE outbox_messages
                            SET status = 'FAILED', locked_until = NULL, last_error = :error
                            WHERE id = :id
                            """)
                    .param("error", error)
                    .param("id", message.id())
                    .update();
            // A customer who cannot receive ZNS still gets the message by SMS.
            if (message.channel() == Channel.ZNS) {
                outbox.enqueue(message.dedupeKey() + ":sms", Channel.SMS, message.recipient(),
                        message.template(), message.body(), null);
            }
        });
        log.warn("Outbox message {} failed after {} attempts: {}", message.id(), message.attempts(), error);
    }
}
