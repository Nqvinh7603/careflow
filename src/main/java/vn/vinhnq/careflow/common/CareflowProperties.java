package vn.vinhnq.careflow.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "careflow")
public record CareflowProperties(
        String webhookSecret,
        int slaMinutes,
        Outbox outbox,
        Ai ai,
        FakeSenders fakeSenders,
        boolean demoEndpoints) {

    public record Outbox(int batchSize, int maxAttempts) {
    }

    public record Ai(String provider, String model) {
    }

    public record FakeSenders(String znsFailSuffix) {
    }
}
