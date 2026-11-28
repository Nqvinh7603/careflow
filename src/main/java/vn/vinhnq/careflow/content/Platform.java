package vn.vinhnq.careflow.content;

public enum Platform {
    FACEBOOK(600),
    INSTAGRAM(400),
    THREADS(300),
    TIKTOK(150),
    YOUTUBE_SHORTS(100),
    ZALO_OA(400);

    /** Rough caption length that reads well on this platform, given to the AI as a limit. */
    public final int maxChars;

    Platform(int maxChars) {
        this.maxChars = maxChars;
    }
}
