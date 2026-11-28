package vn.vinhnq.careflow.demo;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.ObjectMapper;

import vn.vinhnq.careflow.facebook.FacebookGraph;
import vn.vinhnq.careflow.facebook.FacebookLeadAdsController;
import vn.vinhnq.careflow.facebook.SimulatedGraph;
import vn.vinhnq.careflow.lead.LeadController;
import vn.vinhnq.careflow.lead.LeadIntake;
import vn.vinhnq.careflow.lead.WebhookSignature;
import vn.vinhnq.careflow.triage.RuleLeadTriage;

/**
 * Helpers for the demo screen. Test leads go through the real, signed webhooks, so the demo
 * exercises the same code as production. Off when careflow.demo-endpoints=false.
 */
@RestController
@ConditionalOnProperty(name = "careflow.demo-endpoints", havingValue = "true")
class DemoController {

    private final LeadController leads;
    private final WebhookSignature signature;
    private final FacebookLeadAdsController facebookWebhook;
    private final FacebookGraph graph;
    private final ObjectMapper json;
    private final JdbcClient jdbc;

    DemoController(LeadController leads, WebhookSignature signature, FacebookLeadAdsController facebookWebhook,
                   FacebookGraph graph, ObjectMapper json, JdbcClient jdbc) {
        this.leads = leads;
        this.signature = signature;
        this.facebookWebhook = facebookWebhook;
        this.graph = graph;
        this.json = json;
        this.jdbc = jdbc;
    }

    record TestLead(@NotBlank String fullName, @NotBlank String phone, String service, String landingUrl,
                    String message) {
    }

    /** Signs the body the way a landing page form provider would and calls the real webhook. */
    @PostMapping("/api/demo/leads")
    ResponseEntity<Map<String, Object>> sendLead(@Validated @RequestBody TestLead lead) throws Exception {
        LeadIntake intake = new LeadIntake("demo-" + UUID.randomUUID(), lead.fullName(), lead.phone(),
                lead.service(), lead.landingUrl(), null, null, null, lead.message(), null);
        String body = json.writeValueAsString(intake);
        return leads.webhook(signature.sign(body), body);
    }

    /**
     * Simulates a Facebook Lead Ads submission: registers the form answers with the simulated
     * Graph API, then sends a signed leadgen webhook exactly as Facebook would.
     */
    @PostMapping("/api/demo/facebook-lead")
    ResponseEntity<Map<String, Object>> facebookLead(@Validated @RequestBody TestLead lead) throws Exception {
        if (!(graph instanceof SimulatedGraph simulated)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Facebook is live; send a test lead from the Lead Ads testing tool"));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("full_name", lead.fullName());
        fields.put("phone_number", lead.phone());
        if (lead.service() != null) {
            fields.put("service", lead.service());
        }
        if (lead.message() != null && !lead.message().isBlank()) {
            fields.put("ban_can_tu_van_gi", lead.message());
        }
        String leadgenId = simulated.register(fields, "fb-lead-ads-thang12");
        String body = json.writeValueAsString(Map.of("object", "page", "entry", List.of(Map.of(
                "id", "demo-page",
                "time", Instant.now().getEpochSecond(),
                "changes", List.of(Map.of("field", "leadgen", "value", Map.of(
                        "leadgen_id", leadgenId, "page_id", "demo-page", "form_id", "demo-form")))))));
        ResponseEntity<Map<String, Object>> response = facebookWebhook.receive(facebookWebhook.sign(body), body);
        Object ids = response.getBody() == null ? null : response.getBody().get("leadIds");
        Object leadId = ids instanceof List<?> list && !list.isEmpty() ? list.getFirst() : null;
        return ResponseEntity.status(response.getStatusCode()).body(Map.of("leadId", String.valueOf(leadId)));
    }

    private static final List<String> MESSAGES = List.of(
            "Cho em hỏi giá trị mụn bao nhiêu ạ, em muốn đặt lịch cuối tuần này",
            "Da em bị nám 2 năm rồi, bên mình có liệu trình nào không",
            "Em đang tham khảo thôi, khi nào cần em nhắn lại",
            "Mai em rảnh, còn slot buổi chiều không chị",
            "Triệt lông nách hết bao nhiêu buổi vậy ạ",
            "Em muốn tìm hiểu về trẻ hoá da cho mẹ em",
            "");

    @PostMapping("/api/demo/seed")
    @Transactional
    Map<String, Integer> seed() {
        Random random = new Random();
        RuleLeadTriage rules = new RuleLeadTriage();
        List<String> sources = List.of("facebook", "facebook", "facebook", "tiktok", "tiktok", "google", "zalo");
        List<String> services = List.of("Trị mụn", "Trẻ hoá da", "Triệt lông", "Trị nám");
        List<String> names = List.of("Ngọc", "Trang", "Linh", "Hương", "Mai", "Thảo", "Vy", "Nhi", "Hà", "Lan");
        Instant now = Instant.now();
        int count = 60;
        for (int i = 0; i < count; i++) {
            String source = sources.get(random.nextInt(sources.size()));
            String channel = switch (source) {
                case "facebook" -> "FACEBOOK_LEAD_ADS";
                case "zalo" -> "ZALO_FORM";
                default -> "LANDING_PAGE";
            };
            String service = services.get(random.nextInt(services.size()));
            String message = MESSAGES.get(random.nextInt(MESSAGES.size()));
            var triage = rules.triage(service, message.isEmpty() ? null : message);
            // A few recent leads stay uncalled, so the queue and the overdue alert have something to show.
            boolean recent = i < 6;
            Instant created = recent
                    ? now.minus(Duration.ofMinutes(2 + random.nextInt(40)))
                    : now.minus(Duration.ofMinutes(60 + random.nextInt(60 * 24 * 28)));
            boolean contacted = !recent && random.nextInt(100) < 88;
            Instant contactedAt = contacted ? created.plus(Duration.ofMinutes(2 + random.nextInt(40))) : null;
            long leadId = jdbc.sql("""
                            INSERT INTO leads (source_event_id, full_name, phone, service, utm_source, utm_campaign,
                                               source_channel, message, priority, ai_service, ai_summary, triage_status,
                                               status, consultant_id, created_at, first_contacted_at, sla_alerted_at)
                            VALUES (:event, :name, :phone, :service, :source, :campaign, :channel, :message, :priority,
                                    :aiService, :aiSummary, 'DONE', :status, 1 + (:i % 3), :created, :contacted, :alerted)
                            RETURNING id
                            """)
                    .param("event", "seed-" + UUID.randomUUID())
                    .param("name", "Chị " + names.get(random.nextInt(names.size())))
                    .param("phone", String.format("09%08d", random.nextInt(100_000_000)))
                    .param("service", service)
                    .param("source", source)
                    .param("campaign", source + "-thang11")
                    .param("channel", channel)
                    .param("message", message.isEmpty() ? null : message)
                    .param("priority", triage.priority().name())
                    .param("aiService", triage.service())
                    .param("aiSummary", triage.summary())
                    .param("status", contacted ? "CONTACTED" : "NEW")
                    .param("i", i)
                    .param("created", Timestamp.from(created))
                    .param("contacted", contactedAt == null ? null : Timestamp.from(contactedAt))
                    .param("alerted", null)
                    .query(Long.class)
                    .single();

            int bookChance = switch (source) {
                case "google" -> 55;
                case "zalo" -> 50;
                case "facebook" -> 40;
                default -> 25;
            };
            if (contacted && random.nextInt(100) < bookChance) {
                Instant at = contactedAt.plus(Duration.ofDays(1 + random.nextInt(5)));
                boolean past = at.isBefore(now);
                String status = !past ? "BOOKED" : random.nextInt(100) < 75 ? "DONE" : "NO_SHOW";
                long revenue = status.equals("DONE") ? (1 + random.nextInt(8)) * 500_000L : 0;
                jdbc.sql("""
                                INSERT INTO appointments (lead_id, scheduled_at, status, revenue)
                                VALUES (:lead, :at, :status, :revenue)
                                """)
                        .param("lead", leadId)
                        .param("at", Timestamp.from(at))
                        .param("status", status)
                        .param("revenue", revenue)
                        .update();
                jdbc.sql("UPDATE leads SET status = 'BOOKED' WHERE id = :id").param("id", leadId).update();
            }
        }
        return Map.of("leads", count);
    }
}
