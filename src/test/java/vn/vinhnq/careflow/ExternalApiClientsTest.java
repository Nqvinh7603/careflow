package vn.vinhnq.careflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import vn.vinhnq.careflow.care.Channel;
import vn.vinhnq.careflow.care.MessageSender;
import vn.vinhnq.careflow.care.OutboxMessage;
import vn.vinhnq.careflow.common.CareflowProperties;
import vn.vinhnq.careflow.facebook.FacebookGraph;
import vn.vinhnq.careflow.facebook.GraphApiClient;
import vn.vinhnq.careflow.zalo.ZnsSender;

/** The real Graph API and ZNS clients, against a mock HTTP server. */
class ExternalApiClientsTest {

    private final CareflowProperties.Facebook fb = new CareflowProperties.Facebook(
            "https://graph.facebook.com", "v21.0", "verify", "secret", "PAGE1", "TOKEN");
    private final CareflowProperties.Zalo zalo = new CareflowProperties.Zalo(
            "app", "oa-secret", "ZTOKEN", "https://business.openapi.zalo.me/message/template",
            Map.of("APPOINTMENT_REMINDER", "301234"));

    @Test
    void readsALeadFromTheGraphApi() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://graph.facebook.com/v21.0/L1?fields=")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"id":"L1","campaign_name":"mun-t12","ad_name":"Ad A","field_data":[
                          {"name":"full_name","values":["Lan"]},{"name":"phone_number","values":["+84912345678"]}]}
                        """, MediaType.APPLICATION_JSON));

        FacebookGraph.LeadForm lead = new GraphApiClient(builder, fb).getLead("L1");

        assertThat(lead.fields()).containsEntry("full_name", "Lan").containsEntry("phone_number", "+84912345678");
        assertThat(lead.campaignName()).isEqualTo("mun-t12");
        server.verify();
    }

    @Test
    void postsToThePageFeed() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://graph.facebook.com/v21.0/PAGE1/feed"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().formDataContains(Map.of("message", "Hello", "access_token", "TOKEN")))
                .andRespond(withSuccess("{\"id\":\"PAGE1_99\"}", MediaType.APPLICATION_JSON));

        assertThat(new GraphApiClient(builder, fb).publishToPage("Hello")).isEqualTo("PAGE1_99");
        server.verify();
    }

    @Test
    void sendsZnsWithTheApprovedTemplateAndInternationalPhone() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://business.openapi.zalo.me/message/template"))
                .andExpect(header("access_token", "ZTOKEN"))
                .andExpect(jsonPath("$.phone").value("84912345678"))
                .andExpect(jsonPath("$.template_id").value("301234"))
                .andExpect(jsonPath("$.tracking_id").value("appt:1:remind-2h"))
                .andRespond(withSuccess("{\"error\":0,\"message\":\"Success\"}", MediaType.APPLICATION_JSON));

        new ZnsSender(builder, zalo).send(message("APPOINTMENT_REMINDER"));
        server.verify();
    }

    @Test
    void aZnsErrorCodeIsASendFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://business.openapi.zalo.me/message/template"))
                .andRespond(withSuccess("{\"error\":-118,\"message\":\"Zalo account not existed\"}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> new ZnsSender(builder, zalo).send(message("APPOINTMENT_REMINDER")))
                .isInstanceOf(MessageSender.SendFailedException.class)
                .hasMessageContaining("-118");
    }

    @Test
    void aTemplateWithoutAnApprovedIdIsNotSent() {
        assertThatThrownBy(() -> new ZnsSender(RestClient.builder(), zalo).send(message("SURVEY")))
                .isInstanceOf(MessageSender.SendFailedException.class)
                .hasMessageContaining("SURVEY");
    }

    private static OutboxMessage message(String template) {
        return new OutboxMessage(1, "appt:1:remind-2h", Channel.ZNS, "0912345678", template, "Nhắc lịch", 1);
    }
}
