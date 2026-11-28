package vn.vinhnq.careflow.content;

/**
 * Posts an approved caption to a platform and returns the platform's post id. Real adapters
 * (Facebook Graph API, Zalo OA API, TikTok Content Posting API) would implement this.
 */
public interface SocialPublisher {

    String publish(Platform platform, String caption, String hashtags);
}
