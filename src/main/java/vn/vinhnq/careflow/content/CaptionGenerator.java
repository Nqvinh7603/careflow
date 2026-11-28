package vn.vinhnq.careflow.content;

import java.util.List;

public interface CaptionGenerator {

    record Caption(Platform platform, String text, List<String> hashtags) {
    }

    /** Short name stored with each post, so reviewers know whether a human or the AI wrote it. */
    String name();

    /** Returns one caption per requested platform. */
    List<Caption> generate(String brief, List<Platform> platforms);
}
