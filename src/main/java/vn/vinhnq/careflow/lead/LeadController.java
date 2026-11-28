package vn.vinhnq.careflow.lead;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.validation.Validator;

@RestController
public class LeadController {

    private final LeadService leads;
    private final WebhookSignature signature;
    private final ObjectMapper json;
    private final Validator validator;

    public LeadController(LeadService leads, WebhookSignature signature, ObjectMapper json, Validator validator) {
        this.leads = leads;
        this.signature = signature;
        this.json = json;
        this.validator = validator;
    }

    /**
     * Receives leads from forms. The body is read as a raw string because the signature is
     * computed over the exact bytes the sender signed.
     */
    @PostMapping("/api/webhooks/leads")
    public ResponseEntity<Map<String, Object>> webhook(
            @RequestHeader(value = "X-Signature", required = false) String header,
            @RequestBody String body) throws JsonProcessingException {
        if (!signature.isValid(body, header)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "invalid signature"));
        }
        LeadIntake intake = json.readValue(body, LeadIntake.class);
        var violations = validator.validate(intake);
        if (!violations.isEmpty()) {
            var v = violations.iterator().next();
            throw new IllegalArgumentException(v.getPropertyPath() + " " + v.getMessage());
        }
        LeadService.Received received = leads.receive(intake);
        // A retried event still gets a 2xx, otherwise the sender keeps retrying.
        HttpStatus status = received.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .body(Map.of("leadId", received.leadId(), "duplicate", received.duplicate()));
    }

    @GetMapping("/api/leads")
    public List<LeadService.LeadRow> recent() {
        return leads.recent(50);
    }

    @PostMapping("/api/leads/{id}/contacted")
    public void contacted(@PathVariable long id) {
        leads.markContacted(id);
    }
}
