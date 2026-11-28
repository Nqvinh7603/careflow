package vn.vinhnq.careflow.facebook;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import vn.vinhnq.careflow.common.CareflowProperties;
import vn.vinhnq.careflow.lead.LeadIntake;
import vn.vinhnq.careflow.lead.LeadService;

/**
 * Facebook Lead Ads webhook. Facebook first calls GET to verify the endpoint, then POSTs a
 * "leadgen" change for each form submission, signed with the app secret in
 * X-Hub-Signature-256. The payload only carries the leadgen id, so the lead itself is read from
 * the Graph API.
 */
@RestController
public class FacebookLeadAdsController {

    private static final Logger log = LoggerFactory.getLogger(FacebookLeadAdsController.class);

    private final CareflowProperties.Facebook config;
    private final FacebookGraph graph;
    private final LeadService leads;
    private final ObjectMapper json;

    public FacebookLeadAdsController(CareflowProperties props, FacebookGraph graph, LeadService leads,
                                     ObjectMapper json) {
        this.config = props.facebook();
        this.graph = graph;
        this.leads = leads;
        this.json = json;
    }

    @GetMapping("/api/webhooks/facebook")
    public ResponseEntity<String> verify(@RequestParam("hub.mode") String mode,
                                         @RequestParam("hub.verify_token") String token,
                                         @RequestParam("hub.challenge") String challenge) {
        if ("subscribe".equals(mode) && MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8), config.verifyToken().getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.ok(challenge);
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    @PostMapping("/api/webhooks/facebook")
    public ResponseEntity<Map<String, Object>> receive(
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody String body) throws Exception {
        if (!validSignature(body, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "invalid signature"));
        }
        List<Long> leadIds = new ArrayList<>();
        for (JsonNode entry : json.readTree(body).path("entry")) {
            for (JsonNode change : entry.path("changes")) {
                if (!"leadgen".equals(change.path("field").asText())) {
                    continue;
                }
                String leadgenId = change.path("value").path("leadgen_id").asText();
                leadIds.add(save(graph.getLead(leadgenId)));
            }
        }
        return ResponseEntity.ok(Map.of("leadIds", leadIds));
    }

    /** Maps the standard Lead Ads field names; custom questions are kept in the message. */
    private long save(FacebookGraph.LeadForm form) {
        Map<String, String> f = form.fields();
        String message = f.entrySet().stream()
                .filter(e -> !List.of("full_name", "phone_number", "email", "service").contains(e.getKey()))
                .map(e -> e.getValue())
                .reduce((a, b) -> a + "\n" + b)
                .orElse(null);
        LeadIntake intake = new LeadIntake(
                "fb:" + form.leadgenId(),
                f.getOrDefault("full_name", "Khách Facebook"),
                f.get("phone_number"),
                f.get("service"),
                null,
                "facebook",
                "paid_social",
                form.campaignName(),
                message,
                LeadIntake.LeadSource.FACEBOOK_LEAD_ADS);
        long id = leads.receive(intake).leadId();
        log.info("Facebook lead {} saved as #{}", form.leadgenId(), id);
        return id;
    }

    private boolean validSignature(String body, String header) throws Exception {
        if (header == null) {
            return false;
        }
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(config.appSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String expected = "sha256=" + java.util.HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), header.trim().getBytes(StandardCharsets.UTF_8));
    }

    /** Used by the demo endpoint to send a webhook the way Facebook would. */
    public String sign(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(config.appSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "sha256=" + java.util.HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
