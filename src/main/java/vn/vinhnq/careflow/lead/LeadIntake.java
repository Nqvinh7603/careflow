package vn.vinhnq.careflow.lead;

import jakarta.validation.constraints.NotBlank;

/**
 * A lead from any source, after the source adapter (landing page webhook, Facebook Lead Ads,
 * Zalo OA form) has mapped it to one shape. UTM values can come as fields or inside the
 * landing page URL; explicit fields win.
 */
public record LeadIntake(
        @NotBlank String eventId,
        @NotBlank String fullName,
        @NotBlank String phone,
        String service,
        String landingUrl,
        String utmSource,
        String utmMedium,
        String utmCampaign,
        String message,
        LeadSource source) {

    public LeadIntake {
        if (source == null) {
            source = LeadSource.LANDING_PAGE;
        }
    }

    public enum LeadSource { LANDING_PAGE, FACEBOOK_LEAD_ADS, ZALO_FORM }
}
