package vn.vinhnq.careflow.demo;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import vn.vinhnq.careflow.lead.LeadController;
import vn.vinhnq.careflow.lead.LeadIntake;
import vn.vinhnq.careflow.lead.WebhookSignature;

/**
 * Local-only helpers for the demo screen: send a signed test lead, and fill the database with
 * a month of sample leads so the dashboard has something to show. Off when
 * careflow.demo-endpoints=false.
 */
@RestController
@ConditionalOnProperty(name = "careflow.demo-endpoints", havingValue = "true")
class DemoController {

    private final LeadController leads;
    private final WebhookSignature signature;
    private final ObjectMapper json;
    private final JdbcClient jdbc;

    DemoController(LeadController leads, WebhookSignature signature, ObjectMapper json, JdbcClient jdbc) {
        this.leads = leads;
        this.signature = signature;
        this.json = json;
        this.jdbc = jdbc;
    }

    /** Signs the body the way a form provider would and passes it to the real webhook. */
    @PostMapping("/api/demo/leads")
    ResponseEntity<Map<String, Object>> sendLead(@RequestBody LeadIntake intake) throws JsonProcessingException {
        LeadIntake withId = intake.eventId() == null || intake.eventId().isBlank()
                ? new LeadIntake("demo-" + UUID.randomUUID(), intake.fullName(), intake.phone(), intake.service(),
                intake.landingUrl(), intake.utmSource(), intake.utmMedium(), intake.utmCampaign())
                : intake;
        String body = json.writeValueAsString(withId);
        return leads.webhook(signature.sign(body), body);
    }

    @PostMapping("/api/demo/seed")
    @Transactional
    Map<String, Integer> seed() {
        Random random = new Random(42);
        List<String> sources = List.of("facebook", "facebook", "facebook", "tiktok", "tiktok", "google", "zalo");
        List<String> services = List.of("Trị mụn", "Trẻ hoá da", "Triệt lông", "Nâng mũi");
        List<String> names = List.of("Ngọc", "Trang", "Linh", "Hương", "Mai", "Thảo", "Vy", "Nhi", "Hà", "Lan");
        Instant now = Instant.now();
        int count = 60;
        for (int i = 0; i < count; i++) {
            String source = sources.get(random.nextInt(sources.size()));
            Instant created = now.minus(Duration.ofMinutes(30 + random.nextInt(60 * 24 * 28)));
            boolean contacted = random.nextInt(100) < 85;
            Instant contactedAt = contacted ? created.plus(Duration.ofMinutes(2 + random.nextInt(40))) : null;
            long leadId = jdbc.sql("""
                            INSERT INTO leads (source_event_id, full_name, phone, service, utm_source, utm_campaign,
                                               status, consultant_id, created_at, first_contacted_at, sla_alerted_at)
                            VALUES (:event, :name, :phone, :service, :source, :campaign, :status,
                                    1 + (:i % 3), :created, :contacted, :alerted)
                            RETURNING id
                            """)
                    .param("event", "seed-" + UUID.randomUUID())
                    .param("name", "Chị " + names.get(random.nextInt(names.size())))
                    .param("phone", String.format("09%08d", random.nextInt(100_000_000)))
                    .param("service", services.get(random.nextInt(services.size())))
                    .param("source", source)
                    .param("campaign", source + "-thang11")
                    .param("status", contacted ? "CONTACTED" : "NEW")
                    .param("i", i)
                    .param("created", Timestamp.from(created))
                    .param("contacted", contactedAt == null ? null : Timestamp.from(contactedAt))
                    .param("alerted", contacted ? null : Timestamp.from(created.plus(Duration.ofMinutes(15))))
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
