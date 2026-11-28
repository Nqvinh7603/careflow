package vn.vinhnq.careflow.content;

import java.util.List;

/** Offline generator used when no Claude API key is configured. */
class TemplateCaptionGenerator implements CaptionGenerator {

    @Override
    public String name() {
        return "template";
    }

    @Override
    public List<Caption> generate(String brief, List<Platform> platforms) {
        String text = brief.trim();
        return platforms.stream()
                .map(p -> new Caption(p, shorten(text + " Đặt lịch ngay hôm nay để được tư vấn miễn phí.", p.maxChars),
                        List.of("#chamsocda", "#thammy")))
                .toList();
    }

    private static String shorten(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
