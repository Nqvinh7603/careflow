package vn.vinhnq.careflow.triage;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Keyword rules, used when no Claude API key is configured and as the fallback when the AI
 * call fails. Matching ignores Vietnamese accents, so "gấp" and "gap" both count.
 */
public class RuleLeadTriage implements LeadTriage {

    private static final List<String> HOT = List.of(
            "gap", "hom nay", "ngay", "trong tuan", "dat lich", "bao gia", "gia bao nhieu", "chi phi", "con slot");
    private static final List<String> COLD = List.of(
            "tham khao", "tim hieu", "chua can", "de sau", "hoi thu");
    private static final Map<String, String> SERVICES = Map.of(
            "mun", "Trị mụn",
            "nam", "Trị nám",
            "triet long", "Triệt lông",
            "tre hoa", "Trẻ hoá da",
            "nang mui", "Nâng mũi",
            "seo", "Trị sẹo");

    @Override
    public Result triage(String service, String message) {
        String text = fold((service == null ? "" : service) + " " + (message == null ? "" : message));
        Priority priority = HOT.stream().anyMatch(text::contains) ? Priority.HOT
                : COLD.stream().anyMatch(text::contains) ? Priority.COLD
                : Priority.WARM;
        String detected = SERVICES.entrySet().stream()
                .filter(e -> text.contains(e.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(service);
        String summary = message == null || message.isBlank()
                ? "Khách chưa để lại lời nhắn."
                : message.length() <= 120 ? message.trim() : message.trim().substring(0, 119) + "…";
        return new Result(priority, detected, summary);
    }

    static String fold(String s) {
        String noMarks = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noMarks.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }
}
