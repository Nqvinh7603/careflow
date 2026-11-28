package vn.vinhnq.careflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import vn.vinhnq.careflow.lead.LeadIntake;
import vn.vinhnq.careflow.lead.LeadService;
import vn.vinhnq.careflow.lead.WebhookSignature;

@AutoConfigureMockMvc
class LeadWebhookTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    WebhookSignature signature;
    @Autowired
    LeadService leads;

    private static final String BODY = """
            {"eventId":"fb-1001","fullName":"Nguyễn Thị Lan","phone":"+84 912 345 678",
             "service":"Trị mụn","landingUrl":"https://clinic.vn/tri-mun?utm_source=Facebook&utm_medium=cpc&utm_campaign=mun-t11"}
            """;

    @Test
    void rejectsAWrongSignature() throws Exception {
        mvc.perform(post("/api/webhooks/leads").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", "sha256=deadbeef").content(BODY))
                .andExpect(status().isUnauthorized());
        assertThat(count("SELECT count(*) FROM leads")).isZero();
    }

    @Test
    void savesTheLeadWithUtmAndQueuesMessages() throws Exception {
        mvc.perform(post("/api/webhooks/leads").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature.sign(BODY)).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.duplicate").value(false));

        Map<String, Object> lead = jdbc.sql("SELECT phone, utm_source, utm_medium, utm_campaign, consultant_id FROM leads")
                .query().singleRow();
        assertThat(lead).containsEntry("phone", "0912345678")
                .containsEntry("utm_source", "facebook")
                .containsEntry("utm_medium", "cpc")
                .containsEntry("utm_campaign", "mun-t11");
        assertThat(lead.get("consultant_id")).isNotNull();

        List<String> templates = jdbc.sql("SELECT template FROM outbox_messages ORDER BY id").query(String.class).list();
        assertThat(templates).containsExactly("LEAD_THANKS", "LEAD_ASSIGNED");
    }

    @Test
    void aRetriedWebhookDoesNotCreateASecondLead() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/webhooks/leads").contentType(MediaType.APPLICATION_JSON)
                    .header("X-Signature", signature.sign(BODY)).content(BODY));
        }
        mvc.perform(post("/api/webhooks/leads").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature.sign(BODY)).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true));

        assertThat(count("SELECT count(*) FROM leads")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM outbox_messages")).isEqualTo(2);
    }

    @Test
    void rejectsAnInvalidPhone() throws Exception {
        String body = """
                {"eventId":"fb-2","fullName":"Test","phone":"12345"}
                """;
        mvc.perform(post("/api/webhooks/leads").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature.sign(body)).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void assignsLeadsToConsultantsInTurn() {
        for (int i = 0; i < 6; i++) {
            leads.receive(new LeadIntake("evt-" + i, "Khách " + i, "090000000" + i, null, null, "zalo", null, null, null, null));
        }
        List<Long> perConsultant = jdbc.sql("SELECT count(*) FROM leads GROUP BY consultant_id ORDER BY consultant_id")
                .query(Long.class).list();
        assertThat(perConsultant).containsExactly(2L, 2L, 2L);
    }

    @Test
    void inactiveConsultantsGetNoLeads() {
        jdbc.sql("UPDATE consultants SET active = false WHERE id <> 1").update();
        for (int i = 0; i < 3; i++) {
            leads.receive(new LeadIntake("evt-" + i, "Khách " + i, "090000000" + i, null, null, null, null, null, null, null));
        }
        assertThat(count("SELECT count(DISTINCT consultant_id) FROM leads")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM leads WHERE utm_source = 'direct'")).isEqualTo(3);
    }
}
