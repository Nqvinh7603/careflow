package vn.vinhnq.careflow.facebook;

import java.util.Map;

/** The two Graph API calls CareFlow needs: read a Lead Ads submission, and post to the Page. */
public interface FacebookGraph {

    /** A Lead Ads form submission: field name to first value, plus the ad's campaign name. */
    record LeadForm(String leadgenId, Map<String, String> fields, String campaignName, String adName) {
    }

    LeadForm getLead(String leadgenId);

    /** Posts to the Page feed and returns the new post id. */
    String publishToPage(String message);

    boolean live();
}
