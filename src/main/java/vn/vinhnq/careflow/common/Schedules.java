package vn.vinhnq.careflow.common;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import vn.vinhnq.careflow.care.OutboxWorker;
import vn.vinhnq.careflow.care.ReactivationJob;
import vn.vinhnq.careflow.content.ContentService;
import vn.vinhnq.careflow.lead.SlaMonitor;

/** All background jobs in one place. Tests turn this off and call the jobs directly. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "careflow.jobs.enabled", havingValue = "true", matchIfMissing = true)
class Schedules {

    private final OutboxWorker outbox;
    private final SlaMonitor sla;
    private final ContentService content;
    private final ReactivationJob reactivation;

    Schedules(OutboxWorker outbox, SlaMonitor sla, ContentService content, ReactivationJob reactivation) {
        this.outbox = outbox;
        this.sla = sla;
        this.content = content;
        this.reactivation = reactivation;
    }

    @Scheduled(fixedDelay = 5_000)
    void sendOutbox() {
        while (outbox.runOnce() > 0) {
            // keep draining while there are due messages
        }
    }

    @Scheduled(fixedDelay = 60_000)
    void checkLeadSla() {
        sla.runOnce();
    }

    @Scheduled(fixedDelay = 30_000)
    void publishContent() {
        content.publishDue();
    }

    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Ho_Chi_Minh")
    void reactivateCustomers() {
        reactivation.runOnce();
    }
}
