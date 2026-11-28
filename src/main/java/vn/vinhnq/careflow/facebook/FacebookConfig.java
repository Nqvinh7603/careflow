package vn.vinhnq.careflow.facebook;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import vn.vinhnq.careflow.common.CareflowProperties;

@Configuration
class FacebookConfig {

    @Bean
    FacebookGraph facebookGraph(CareflowProperties props, RestClient.Builder builder) {
        return props.facebook().live() ? new GraphApiClient(builder, props.facebook()) : new SimulatedGraph();
    }
}
