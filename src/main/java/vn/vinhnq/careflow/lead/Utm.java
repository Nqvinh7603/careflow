package vn.vinhnq.careflow.lead;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** UTM tags of a lead. utm_source is lower-cased so "Facebook" and "facebook" count as one channel. */
public record Utm(String source, String medium, String campaign) {

    static Utm of(LeadIntake intake) {
        Map<String, String> fromUrl = queryParams(intake.landingUrl());
        String source = firstNonBlank(intake.utmSource(), fromUrl.get("utm_source"), "direct");
        return new Utm(
                source.trim().toLowerCase(Locale.ROOT),
                firstNonBlank(intake.utmMedium(), fromUrl.get("utm_medium"), null),
                firstNonBlank(intake.utmCampaign(), fromUrl.get("utm_campaign"), null));
    }

    private static Map<String, String> queryParams(String url) {
        Map<String, String> params = new HashMap<>();
        if (url == null || url.isBlank()) {
            return params;
        }
        String query;
        try {
            query = URI.create(url.trim()).getRawQuery();
        } catch (IllegalArgumentException e) {
            return params;
        }
        if (query == null) {
            return params;
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                params.putIfAbsent(
                        URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return params;
    }

    private static String firstNonBlank(String a, String b, String fallback) {
        if (a != null && !a.isBlank()) {
            return a;
        }
        if (b != null && !b.isBlank()) {
            return b;
        }
        return fallback;
    }
}
