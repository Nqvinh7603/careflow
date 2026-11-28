package vn.vinhnq.careflow.common;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;

/** One Claude API client for the whole app, created only when careflow.ai.provider=claude. */
@Configuration
@ConditionalOnProperty(name = "careflow.ai.provider", havingValue = "claude")
class AiConfig {

    @Bean
    AnthropicClient anthropicClient() {
        // Reads ANTHROPIC_API_KEY from the environment.
        return AnthropicOkHttpClient.fromEnv();
    }
}
