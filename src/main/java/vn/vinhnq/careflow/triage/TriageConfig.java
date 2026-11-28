package vn.vinhnq.careflow.triage;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.anthropic.client.AnthropicClient;

import vn.vinhnq.careflow.common.CareflowProperties;

@Configuration
class TriageConfig {

    @Bean
    LeadTriage leadTriage(ObjectProvider<AnthropicClient> claude, CareflowProperties props) {
        AnthropicClient client = claude.getIfAvailable();
        return client == null ? new RuleLeadTriage() : new ClaudeLeadTriage(client, props.ai().model());
    }
}
