package vn.vinhnq.careflow.content;

import org.springframework.stereotype.Component;

import vn.vinhnq.careflow.facebook.FacebookGraph;

/**
 * Picks the publisher for a platform: Facebook posts go through the Graph API (live or
 * simulated, see FacebookGraph); other platforms are simulated for now.
 */
@Component
class Publishers implements SocialPublisher {

    private final FacebookGraph facebook;
    private final FakeSocialPublisher simulated = new FakeSocialPublisher();

    Publishers(FacebookGraph facebook) {
        this.facebook = facebook;
    }

    @Override
    public String publish(Platform platform, String caption, String hashtags) {
        if (platform == Platform.FACEBOOK) {
            String text = hashtags == null || hashtags.isBlank() ? caption : caption + "\n\n" + hashtags;
            return facebook.publishToPage(text);
        }
        return simulated.publish(platform, caption, hashtags);
    }
}
