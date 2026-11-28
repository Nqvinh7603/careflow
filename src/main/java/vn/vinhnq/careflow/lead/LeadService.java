package vn.vinhnq.careflow.lead;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.vinhnq.careflow.care.Channel;
import vn.vinhnq.careflow.care.Outbox;
import vn.vinhnq.careflow.common.NotFoundException;
import vn.vinhnq.careflow.common.Phones;

@Service
public class LeadService {

    private final JdbcClient jdbc;
    private final Outbox outbox;

    public LeadService(JdbcClient jdbc, Outbox outbox) {
        this.jdbc = jdbc;
        this.outbox = outbox;
    }

    public record Received(long leadId, boolean duplicate, Long consultantId) {
    }

    /**
     * Saves a lead, assigns it to a consultant, thanks the customer by ZNS, and tells the
     * consultant on Zalo. A repeated event id (the source retried its webhook) changes nothing.
     */
    @Transactional
    public Received receive(LeadIntake intake) {
        String phone = Phones.normalize(intake.phone());
        Utm utm = Utm.of(intake);

        Optional<Long> inserted = jdbc.sql("""
                        INSERT INTO leads (source_event_id, full_name, phone, service, utm_source, utm_medium, utm_campaign,
                                           message, source_channel)
                        VALUES (:eventId, :name, :phone, :service, :source, :medium, :campaign, :message, :channel)
                        ON CONFLICT (source_event_id) DO NOTHING
                        RETURNING id
                        """)
                .param("eventId", intake.eventId())
                .param("name", intake.fullName().trim())
                .param("phone", phone)
                .param("service", intake.service())
                .param("source", utm.source())
                .param("medium", utm.medium())
                .param("campaign", utm.campaign())
                .param("message", blankToNull(intake.message()))
                .param("channel", intake.source().name())
                .query(Long.class)
                .optional();

        if (inserted.isEmpty()) {
            long existing = jdbc.sql("SELECT id FROM leads WHERE source_event_id = :eventId")
                    .param("eventId", intake.eventId())
                    .query(Long.class)
                    .single();
            return new Received(existing, true, null);
        }

        long leadId = inserted.get();
        Optional<Consultant> consultant = assign(leadId);
        outbox.enqueue("lead:" + leadId + ":thanks", Channel.ZNS, phone, "LEAD_THANKS",
                "Cảm ơn " + intake.fullName().trim() + " đã đăng ký, tư vấn viên sẽ gọi bạn trong 15 phút.", null);
        consultant.ifPresent(c -> outbox.enqueue("lead:" + leadId + ":assigned", Channel.ZALO_OA, c.phone(),
                "LEAD_ASSIGNED", "Lead mới #" + leadId + " (" + utm.source() + "): " + intake.fullName().trim()
                        + ", " + Phones.mask(phone) + ". Gọi trong 15 phút.", null));
        return new Received(leadId, false, consultant.map(Consultant::id).orElse(null));
    }

    private record Consultant(long id, String phone) {
    }

    /**
     * Round robin: the active consultant who got a lead longest ago gets this one. SKIP LOCKED
     * lets two webhooks arriving together pick different consultants instead of waiting.
     */
    private Optional<Consultant> assign(long leadId) {
        Optional<Consultant> consultant = jdbc.sql("""
                        UPDATE consultants SET last_assigned_at = clock_timestamp()
                        WHERE id = (
                            SELECT id FROM consultants
                            WHERE active
                            ORDER BY last_assigned_at NULLS FIRST, id
                            LIMIT 1
                            FOR UPDATE SKIP LOCKED)
                        RETURNING id, phone
                        """)
                .query((rs, i) -> new Consultant(rs.getLong("id"), rs.getString("phone")))
                .optional();
        consultant.ifPresent(c -> jdbc.sql("UPDATE leads SET consultant_id = :cid WHERE id = :id")
                .param("cid", c.id())
                .param("id", leadId)
                .update());
        return consultant;
    }

    @Transactional
    public void markContacted(long leadId) {
        int updated = jdbc.sql("""
                        UPDATE leads
                        SET status = CASE WHEN status = 'NEW' THEN 'CONTACTED' ELSE status END,
                            first_contacted_at = coalesce(first_contacted_at, now())
                        WHERE id = :id
                        """)
                .param("id", leadId)
                .update();
        if (updated == 0) {
            throw new NotFoundException("lead " + leadId + " not found");
        }
    }

    public record LeadRow(long id, String fullName, String phone, String service, String utmSource,
                          String utmCampaign, String sourceChannel, String status, String consultant,
                          Instant createdAt, Instant firstContactedAt, boolean overdue, String message,
                          String priority, String aiService, String aiSummary, String triageStatus) {
    }

    /**
     * The consultants' queue: leads nobody has called yet come first, hottest first, oldest
     * first within the same priority; then everything else, newest first.
     */
    public List<LeadRow> queue(int limit) {
        return jdbc.sql("""
                        SELECT l.id, l.full_name, l.phone, l.service, l.utm_source, l.utm_campaign, l.source_channel,
                               l.status, c.name AS consultant, l.created_at, l.first_contacted_at,
                               (l.status = 'NEW' AND l.first_contacted_at IS NULL
                                AND l.created_at < now() - make_interval(mins => 15)) AS overdue,
                               l.message, l.priority, l.ai_service, l.ai_summary, l.triage_status
                        FROM leads l LEFT JOIN consultants c ON c.id = l.consultant_id
                        ORDER BY (l.status = 'NEW') DESC,
                                 CASE WHEN l.status = 'NEW' THEN
                                     CASE l.priority WHEN 'HOT' THEN 0 WHEN 'WARM' THEN 1 WHEN 'COLD' THEN 2 ELSE 1 END
                                 END,
                                 CASE WHEN l.status = 'NEW' THEN l.created_at END ASC,
                                 l.created_at DESC
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query((rs, i) -> new LeadRow(
                        rs.getLong("id"), rs.getString("full_name"), Phones.mask(rs.getString("phone")),
                        rs.getString("service"), rs.getString("utm_source"), rs.getString("utm_campaign"),
                        rs.getString("source_channel"), rs.getString("status"), rs.getString("consultant"),
                        rs.getTimestamp("created_at").toInstant(),
                        Optional.ofNullable(rs.getTimestamp("first_contacted_at")).map(t -> t.toInstant()).orElse(null),
                        rs.getBoolean("overdue"), rs.getString("message"), rs.getString("priority"),
                        rs.getString("ai_service"), rs.getString("ai_summary"), rs.getString("triage_status")))
                .list();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
