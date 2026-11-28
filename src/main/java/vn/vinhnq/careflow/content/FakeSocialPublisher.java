package vn.vinhnq.careflow.content;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class FakeSocialPublisher implements SocialPublisher {

    private static final Logger log = LoggerFactory.getLogger(FakeSocialPublisher.class);

    @Override
    public String publish(Platform platform, String caption, String hashtags) {
        String id = platform.name().toLowerCase() + "_" + UUID.randomUUID().toString().substring(0, 8);
        log.info("Published to {} as {}: {}", platform, id, caption);
        return id;
    }
}
