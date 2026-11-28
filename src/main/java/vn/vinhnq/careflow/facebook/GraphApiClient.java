package vn.vinhnq.careflow.facebook;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import vn.vinhnq.careflow.common.CareflowProperties;

/** Real Graph API calls with a Page access token. */
public class GraphApiClient implements FacebookGraph {

    private final RestClient http;
    private final CareflowProperties.Facebook config;

    public GraphApiClient(RestClient.Builder builder, CareflowProperties.Facebook config) {
        this.http = builder.baseUrl(config.graphUrl() + "/" + config.graphVersion()).build();
        this.config = config;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GraphLead(String id,
                     @JsonProperty("field_data") List<Field> fieldData,
                     @JsonProperty("campaign_name") String campaignName,
                     @JsonProperty("ad_name") String adName) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Field(String name, List<String> values) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Created(String id) {
    }

    @Override
    public LeadForm getLead(String leadgenId) {
        GraphLead lead = http.get()
                .uri(uri -> uri.path("/{id}")
                        .queryParam("fields", "id,field_data,campaign_name,ad_name")
                        .queryParam("access_token", config.pageAccessToken())
                        .build(leadgenId))
                .retrieve()
                .body(GraphLead.class);
        if (lead == null || lead.fieldData() == null) {
            throw new IllegalStateException("Graph API returned no field data for lead " + leadgenId);
        }
        Map<String, String> fields = new HashMap<>();
        for (Field f : lead.fieldData()) {
            if (f.values() != null && !f.values().isEmpty()) {
                fields.put(f.name(), f.values().getFirst());
            }
        }
        return new LeadForm(leadgenId, fields, lead.campaignName(), lead.adName());
    }

    @Override
    public String publishToPage(String message) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("message", message);
        form.add("access_token", config.pageAccessToken());
        Created created = http.post()
                .uri("/{pageId}/feed", config.pageId())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Created.class);
        if (created == null || created.id() == null) {
            throw new IllegalStateException("Graph API returned no post id");
        }
        return created.id();
    }

    @Override
    public boolean live() {
        return true;
    }
}
