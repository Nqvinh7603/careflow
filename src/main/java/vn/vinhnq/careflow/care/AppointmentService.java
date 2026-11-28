package vn.vinhnq.careflow.care;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.vinhnq.careflow.common.NotFoundException;

/**
 * Appointments and the customer messages they schedule: confirmation, reminders 24h and 2h
 * before, care message the day after treatment, a survey a week later, and a rebooking
 * message after a no-show.
 */
@Service
public class AppointmentService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final JdbcClient jdbc;
    private final Outbox outbox;

    public AppointmentService(JdbcClient jdbc, Outbox outbox) {
        this.jdbc = jdbc;
        this.outbox = outbox;
    }

    public enum Status { BOOKED, ARRIVED, NO_SHOW, DONE, CANCELLED }

    @Transactional
    public long book(long leadId, Instant scheduledAt) {
        Customer customer = customer(leadId);
        if (!scheduledAt.isAfter(Instant.now())) {
            throw new IllegalArgumentException("appointment must be in the future");
        }
        long id = jdbc.sql("""
                        INSERT INTO appointments (lead_id, scheduled_at) VALUES (:leadId, :at) RETURNING id
                        """)
                .param("leadId", leadId)
                .param("at", Timestamp.from(scheduledAt))
                .query(Long.class)
                .single();
        jdbc.sql("""
                        UPDATE leads SET status = 'BOOKED', first_contacted_at = coalesce(first_contacted_at, now())
                        WHERE id = :id
                        """)
                .param("id", leadId)
                .update();

        String when = TIME.format(scheduledAt);
        String key = "appt:" + id + ":";
        outbox.enqueue(key + "confirm", Channel.ZNS, customer.phone(), "APPOINTMENT_CONFIRMED",
                "Chào " + customer.name() + ", lịch hẹn của bạn lúc " + when + " đã được xác nhận.", null);
        scheduleIfFuture(key + "remind-24h", customer, scheduledAt.minus(Duration.ofHours(24)),
                "APPOINTMENT_REMINDER", "Nhắc lịch: bạn có hẹn lúc " + when + " ngày mai.");
        scheduleIfFuture(key + "remind-2h", customer, scheduledAt.minus(Duration.ofHours(2)),
                "APPOINTMENT_REMINDER", "Nhắc lịch: bạn có hẹn lúc " + when + ", hẹn gặp bạn sau 2 giờ nữa.");
        return id;
    }

    @Transactional
    public void updateStatus(long appointmentId, Status status, long revenue) {
        record Row(long leadId, Instant scheduledAt, String status) {
        }
        Row row = jdbc.sql("SELECT lead_id, scheduled_at, status FROM appointments WHERE id = :id FOR UPDATE")
                .param("id", appointmentId)
                .query((rs, i) -> new Row(rs.getLong(1), rs.getTimestamp(2).toInstant(), rs.getString(3)))
                .optional()
                .orElseThrow(() -> new NotFoundException("appointment " + appointmentId + " not found"));
        if (row.status().equals("DONE") || row.status().equals("CANCELLED")) {
            throw new IllegalStateException("appointment is already " + row.status());
        }
        if (status == Status.DONE && revenue <= 0) {
            throw new IllegalArgumentException("revenue is required when the treatment is done");
        }

        jdbc.sql("UPDATE appointments SET status = :status, revenue = :revenue WHERE id = :id")
                .param("status", status.name())
                .param("revenue", status == Status.DONE ? revenue : 0)
                .param("id", appointmentId)
                .update();

        Customer customer = customer(row.leadId());
        String key = "appt:" + appointmentId + ":";
        Instant now = Instant.now();
        switch (status) {
            case DONE -> {
                outbox.enqueue(key + "care-d1", Channel.ZNS, customer.phone(), "AFTERCARE",
                        "Chào " + customer.name() + ", sau buổi điều trị hôm qua bạn thấy thế nào? "
                                + "Nhớ giữ ẩm và tránh nắng nhé.", now.plus(Duration.ofDays(1)));
                outbox.enqueue(key + "survey-d7", Channel.ZNS, customer.phone(), "SURVEY",
                        "Bạn chấm điểm dịch vụ giúp phòng khám nhé, chỉ mất 30 giây.", now.plus(Duration.ofDays(7)));
            }
            case NO_SHOW -> {
                outbox.cancelPending(key + "remind");
                outbox.enqueue(key + "rebook", Channel.ZNS, customer.phone(), "REBOOK",
                        "Hôm nay bạn chưa đến được, bạn muốn đặt lại lịch khác không?", now.plus(Duration.ofHours(1)));
            }
            case CANCELLED -> outbox.cancelPending(key);
            case ARRIVED -> outbox.cancelPending(key + "remind");
            case BOOKED -> {
            }
        }
    }

    private void scheduleIfFuture(String key, Customer customer, Instant at, String template, String body) {
        if (at.isAfter(Instant.now())) {
            outbox.enqueue(key, Channel.ZNS, customer.phone(), template, body, at);
        }
    }

    private Customer customer(long leadId) {
        return jdbc.sql("SELECT full_name, phone FROM leads WHERE id = :id")
                .param("id", leadId)
                .query((rs, i) -> new Customer(rs.getString(1), rs.getString(2)))
                .optional()
                .orElseThrow(() -> new NotFoundException("lead " + leadId + " not found"));
    }

    private record Customer(String name, String phone) {
    }
}
