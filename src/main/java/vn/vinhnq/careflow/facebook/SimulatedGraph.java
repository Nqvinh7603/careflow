package vn.vinhnq.careflow.facebook;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stands in for the Graph API when no Page access token is configured. The demo endpoint
 * registers a lead form here, then sends a real signed Lead Ads webhook, so everything after
 * the Graph API call runs exactly as in production.
 */
public class SimulatedGraph implements FacebookGraph {

    private static final Logger log = LoggerFactory.getLogger(SimulatedGraph.class);

    private final Map<String, LeadForm> leads = new ConcurrentHashMap<>();

    public String register(Map<String, String> fields, String campaignName) {
        String id = "sim-" + UUID.randomUUID();
        leads.put(id, new LeadForm(id, fields, campaignName, "Demo ad"));
        return id;
    }

    @Override
    public LeadForm getLead(String leadgenId) {
        LeadForm lead = leads.remove(leadgenId);
        if (lead == null) {
            throw new IllegalArgumentException("unknown lead " + leadgenId);
        }
        return lead;
    }

    @Override
    public String publishToPage(String message) {
        String id = "page_" + UUID.randomUUID().toString().substring(0, 8);
        log.info("Simulated Facebook Page post {}: {}", id, message);
        return id;
    }

    @Override
    public boolean live() {
        return false;
    }
}
