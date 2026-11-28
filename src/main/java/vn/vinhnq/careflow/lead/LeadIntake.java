package vn.vinhnq.careflow.lead;

import jakarta.validation.constraints.NotBlank;

/**
 * A form submission from a landing page, Facebook Lead Ads, or Zalo form, after the
 * integration layer has mapped it to one shape. UTM values can come as fields or inside
 * the landing page URL; explicit fields win.
 */
public record LeadIntake(
        @NotBlank String eventId,
        @NotBlank String fullName,
        @NotBlank String phone,
        String service,
        String landingUrl,
        String utmSource,
        String utmMedium,
        String utmCampaign) {
}
