package vn.vinhnq.careflow.zalo;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import vn.vinhnq.careflow.care.Channel;
import vn.vinhnq.careflow.care.MessageSender;
import vn.vinhnq.careflow.care.OutboxMessage;
import vn.vinhnq.careflow.common.CareflowProperties;

/**
 * Sends Zalo Notification Service messages. ZNS only sends templates Zalo has approved, so each
 * of our template names maps to an approved template id; the message text goes in as the
 * template's "content" parameter. Phone numbers go out as 84xxxxxxxxx.
 */
public class ZnsSender implements MessageSender {

    private final RestClient http;
    private final CareflowProperties.Zalo config;

    public ZnsSender(RestClient.Builder builder, CareflowProperties.Zalo config) {
        this.http = builder.build();
        this.config = config;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ZnsResponse(int error, String message) {
    }

    @Override
    public Channel channel() {
        return Channel.ZNS;
    }

    @Override
    public void send(OutboxMessage m) {
        String templateId = config.znsTemplates() == null ? null : config.znsTemplates().get(m.template());
        if (templateId == null || templateId.isBlank()) {
            throw new SendFailedException("no approved ZNS template for " + m.template());
        }
        ZnsResponse response;
        try {
            response = http.post()
                    .uri(config.znsUrl())
                    .header("access_token", config.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "phone", "84" + m.recipient().substring(1),
                            "template_id", templateId,
                            "template_data", Map.of("content", m.body()),
                            // Zalo returns this id in delivery callbacks.
                            "tracking_id", m.dedupeKey()))
                    .retrieve()
                    .body(ZnsResponse.class);
        } catch (RestClientException e) {
            throw new SendFailedException("ZNS request failed: " + e.getMessage());
        }
        if (response == null || response.error() != 0) {
            throw new SendFailedException("ZNS error " + (response == null ? "?" : response.error() + " " + response.message()));
        }
    }
}
