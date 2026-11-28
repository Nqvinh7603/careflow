package vn.vinhnq.careflow.care;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.vinhnq.careflow.common.Phones;

@RestController
public class AppointmentController {

    private final AppointmentService appointments;
    private final JdbcClient jdbc;

    public AppointmentController(AppointmentService appointments, JdbcClient jdbc) {
        this.appointments = appointments;
        this.jdbc = jdbc;
    }

    public record BookRequest(@NotNull Instant scheduledAt) {
    }

    public record StatusRequest(@NotNull AppointmentService.Status status, long revenue) {
    }

    @PostMapping("/api/leads/{leadId}/appointments")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> book(@PathVariable long leadId, @Validated @RequestBody BookRequest request) {
        return Map.of("appointmentId", appointments.book(leadId, request.scheduledAt()));
    }

    @PostMapping("/api/appointments/{id}/status")
    public void updateStatus(@PathVariable long id, @Validated @RequestBody StatusRequest request) {
        appointments.updateStatus(id, request.status(), request.revenue());
    }

    public record OutboxRow(long id, String channel, String recipient, String template, String status,
                            int attempts, Instant sendAfter, String lastError) {
    }

    /** Latest outgoing messages, with phone numbers masked. */
    @GetMapping("/api/outbox")
    public List<OutboxRow> outbox() {
        return jdbc.sql("""
                        SELECT id, channel, recipient, template, status, attempts, send_after, last_error
                        FROM outbox_messages ORDER BY id DESC LIMIT 50
                        """)
                .query((rs, i) -> new OutboxRow(rs.getLong("id"), rs.getString("channel"),
                        Phones.mask(rs.getString("recipient")), rs.getString("template"), rs.getString("status"),
                        rs.getInt("attempts"), rs.getTimestamp("send_after").toInstant(), rs.getString("last_error")))
                .list();
    }
}
