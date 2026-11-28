package vn.vinhnq.careflow.common;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "careflow")
public record CareflowProperties(
        String webhookSecret,
        int slaMinutes,
        Outbox outbox,
        Ai ai,
        FakeSenders fakeSenders,
        boolean demoEndpoints,
        Facebook facebook,
        Zalo zalo) {

    public record Outbox(int batchSize, int maxAttempts) {
    }

    public record Ai(String provider, String model) {
    }

    public record FakeSenders(String znsFailSuffix) {
    }

    /**
     * Facebook app and Page settings. Lead Ads webhooks need verifyToken and appSecret; reading
     * a lead and posting to the Page need pageAccessToken. Without a token both run simulated.
     */
    public record Facebook(String graphUrl, String graphVersion, String verifyToken, String appSecret,
                           String pageId, String pageAccessToken) {

        public boolean live() {
            return pageAccessToken != null && !pageAccessToken.isBlank();
        }
    }

    /**
     * Zalo Official Account settings. oaSecretKey verifies OA webhooks; accessToken and the
     * template ids send ZNS. Without an access token, ZNS runs simulated.
     */
    public record Zalo(String appId, String oaSecretKey, String accessToken, String znsUrl,
                       Map<String, String> znsTemplates) {

        public boolean live() {
            return accessToken != null && !accessToken.isBlank();
        }
    }
}
