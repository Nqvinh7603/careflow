package vn.vinhnq.careflow.care;

public record OutboxMessage(
        long id,
        String dedupeKey,
        Channel channel,
        String recipient,
        String template,
        String body,
        int attempts) {
}
