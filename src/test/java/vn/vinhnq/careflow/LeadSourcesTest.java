package vn.vinhnq.careflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import vn.vinhnq.careflow.facebook.FacebookGraph;
import vn.vinhnq.careflow.facebook.FacebookLeadAdsController;
import vn.vinhnq.careflow.facebook.SimulatedGraph;
import vn.vinhnq.careflow.zalo.ZaloOaWebhookController;

@AutoConfigureMockMvc
class LeadSourcesTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    FacebookLeadAdsController facebook;
    @Autowired
    FacebookGraph graph;
    @Autowired
    ZaloOaWebhookController zalo;

    @Test
    void facebookVerificationEchoesTheChallengeOnlyForTheRightToken() throws Exception {
        mvc.perform(get("/api/webhooks/facebook")
                        .param("hub.mode", "subscribe").param("hub.verify_token", "dev-verify-token")
                        .param("hub.challenge", "12345"))
                .andExpect(status().isOk())
                .andExpect(content().string("12345"));
        mvc.perform(get("/api/webhooks/facebook")
                        .param("hub.mode", "subscribe").param("hub.verify_token", "wrong")
                        .param("hub.challenge", "12345"))
                .andExpect(status().isForbidden());
    }

    @Test
    void facebookLeadIsReadFromTheGraphApiAndSaved() throws Exception {
        String leadgenId = ((SimulatedGraph) graph).register(Map.of(
                "full_name", "Trần Mai", "phone_number", "+84987654321", "service", "Trị nám",
                "ban_can_gi", "Cho em đặt lịch hôm nay"), "nam-thang12");
        String body = """
                {"object":"page","entry":[{"id":"1","time":1,"changes":[{"field":"leadgen",
                 "value":{"leadgen_id":"%s","page_id":"1","form_id":"2"}}]}]}
                """.formatted(leadgenId);

        mvc.perform(post("/api/webhooks/facebook").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Hub-Signature-256", facebook.sign(body)).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leadIds.length()").value(1));

        Map<String, Object> lead = jdbc.sql("""
                        SELECT phone, source_channel, utm_source, utm_medium, utm_campaign, message FROM leads
                        """).query().singleRow();
        assertThat(lead).containsEntry("phone", "0987654321")
                .containsEntry("source_channel", "FACEBOOK_LEAD_ADS")
                .containsEntry("utm_source", "facebook")
                .containsEntry("utm_medium", "paid_social")
                .containsEntry("utm_campaign", "nam-thang12")
                .containsEntry("message", "Cho em đặt lịch hôm nay");
    }

    @Test
    void facebookWebhookWithAWrongSignatureIsRejected() throws Exception {
        mvc.perform(post("/api/webhooks/facebook").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Hub-Signature-256", "sha256=00").content("{\"entry\":[]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theDemoFacebookLeadGoesThroughTheRealWebhook() throws Exception {
        mvc.perform(post("/api/demo/facebook-lead").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Lê Vy","phone":"0911222333","service":"Trị mụn","message":"giá bao nhiêu"}
                                """))
                .andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM leads WHERE source_channel = 'FACEBOOK_LEAD_ADS'")).isEqualTo(1);
    }

    @Test
    void zaloFormSubmissionBecomesALead() throws Exception {
        String body = """
                {"app_id":"dev-app","event_name":"user_submit_info","timestamp":"1764000000000",
                 "sender":{"id":"u-42"},"recipient":{"id":"oa-1"},
                 "info":{"name":"Phạm Hà","phone":"84933444555","address":"Quận 7"}}
                """;
        mvc.perform(post("/api/webhooks/zalo").contentType(MediaType.APPLICATION_JSON)
                        .header("X-ZEvent-Signature", zalo.sign(body, "1764000000000")).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(false));

        Map<String, Object> lead = jdbc.sql("SELECT phone, source_channel, utm_source FROM leads").query().singleRow();
        assertThat(lead).containsEntry("phone", "0933444555")
                .containsEntry("source_channel", "ZALO_FORM")
                .containsEntry("utm_source", "zalo");
    }

    @Test
    void zaloEventsWithAWrongSignatureOrOtherTypesCreateNoLead() throws Exception {
        String submit = """
                {"event_name":"user_submit_info","timestamp":"1","sender":{"id":"u"},"info":{"name":"A","phone":"0900000001"}}
                """;
        mvc.perform(post("/api/webhooks/zalo").contentType(MediaType.APPLICATION_JSON)
                        .header("X-ZEvent-Signature", "mac=00").content(submit))
                .andExpect(status().isUnauthorized());

        String follow = """
                {"event_name":"follow","timestamp":"2","follower":{"id":"u"}}
                """;
        mvc.perform(post("/api/webhooks/zalo").contentType(MediaType.APPLICATION_JSON)
                        .header("X-ZEvent-Signature", zalo.sign(follow, "2")).content(follow))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ignored").value(true));

        assertThat(count("SELECT count(*) FROM leads")).isZero();
    }
}
