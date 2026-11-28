package vn.vinhnq.careflow.care;

import java.time.YearMonth;
import java.time.ZoneId;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import vn.vinhnq.careflow.common.JobLock;

/**
 * Invites back customers whose last finished treatment was over 90 days ago and who have no
 * upcoming appointment. The dedupe key holds the month, so a customer gets at most one
 * invitation per month however often the job runs.
 */
@Component
public class ReactivationJob {

    private final JdbcClient jdbc;
    private final JobLock lock;
    private final Outbox outbox;

    public ReactivationJob(JdbcClient jdbc, JobLock lock, Outbox outbox) {
        this.jdbc = jdbc;
        this.lock = lock;
        this.outbox = outbox;
    }

    @Transactional
    public int runOnce() {
        if (!lock.tryLock("reactivation")) {
            return 0;
        }
        record Customer(long leadId, String name, String phone) {
        }
        var customers = jdbc.sql("""
                        SELECT l.id, l.full_name, l.phone
                        FROM leads l
                        JOIN appointments a ON a.lead_id = l.id
                        GROUP BY l.id
                        HAVING max(a.scheduled_at) FILTER (WHERE a.status = 'DONE') < now() - interval '90 days'
                           AND count(*) FILTER (WHERE a.status = 'BOOKED' AND a.scheduled_at > now()) = 0
                        """)
                .query((rs, i) -> new Customer(rs.getLong(1), rs.getString(2), rs.getString(3)))
                .list();

        String month = YearMonth.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString();
        int sent = 0;
        for (Customer c : customers) {
            if (outbox.enqueue("reactivate:" + c.leadId() + ":" + month, Channel.ZNS, c.phone(), "REACTIVATION",
                    "Chào " + c.name() + ", đã lâu chưa gặp bạn. Phòng khám tặng bạn ưu đãi tái khám trong tháng này.",
                    null)) {
                sent++;
            }
        }
        return sent;
    }
}
