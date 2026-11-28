package vn.vinhnq.careflow.zalo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import vn.vinhnq.careflow.common.CareflowProperties;
import vn.vinhnq.careflow.lead.LeadIntake;
import vn.vinhnq.careflow.lead.LeadService;

/**
 * Zalo Official Account webhook. When a follower fills in the OA's "request user info" form,
 * Zalo sends a user_submit_info event with their name and phone. The event is signed:
 * X-ZEvent-Signature = "mac=" + sha256(appId + body + timestamp + OA secret key).
 */
@RestController
public class ZaloOaWebhookController {

    private final CareflowProperties.Zalo config;
    private final LeadService leads;
    private final ObjectMapper json;

    public ZaloOaWebhookController(CareflowProperties props, LeadService leads, ObjectMapper json) {
        this.config = props.zalo();
        this.leads = leads;
        this.json = json;
    }

    @PostMapping("/api/webhooks/zalo")
    public ResponseEntity<Map<String, Object>> receive(
            @RequestHeader(value = "X-ZEvent-Signature", required = false) String signature,
            @RequestBody String body) throws Exception {
        JsonNode event = json.readTree(body);
        String timestamp = event.path("timestamp").asText();
        if (signature == null || !MessageDigest.isEqual(
                sign(body, timestamp).getBytes(StandardCharsets.UTF_8),
                signature.trim().getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "invalid signature"));
        }
        if (!"user_submit_info".equals(event.path("event_name").asText())) {
            // Other OA events (messages, follows) are acknowledged and ignored.
            return ResponseEntity.ok(Map.of("ignored", true));
        }
        JsonNode info = event.path("info");
        String userId = event.path("sender").path("id").asText();
        LeadIntake intake = new LeadIntake(
                "zalo:" + userId + ":" + timestamp,
                info.path("name").asText("Khách Zalo"),
                info.path("phone").asText(null),
                null,
                null,
                "zalo",
                "oa_form",
                null,
                info.path("address").asText(null),
                LeadIntake.LeadSource.ZALO_FORM);
        LeadService.Received received = leads.receive(intake);
        return ResponseEntity.ok(Map.of("leadId", received.leadId(), "duplicate", received.duplicate()));
    }

    public String sign(String body, String timestamp) throws NoSuchAlgorithmException {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        byte[] hash = sha.digest((config.appId() + body + timestamp + config.oaSecretKey())
                .getBytes(StandardCharsets.UTF_8));
        return "mac=" + HexFormat.of().formatHex(hash);
    }
}
