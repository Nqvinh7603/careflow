package vn.vinhnq.careflow.content;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;

import vn.vinhnq.careflow.common.CareflowProperties;

@Configuration
class ContentConfig {

    private static final Logger log = LoggerFactory.getLogger(ContentConfig.class);

    @Bean
    CaptionGenerator captionGenerator(CareflowProperties props) {
        if ("claude".equalsIgnoreCase(props.ai().provider())) {
            log.info("Captions: Claude API, model {}", props.ai().model());
            // Reads ANTHROPIC_API_KEY from the environment.
            return new ClaudeCaptionGenerator(AnthropicOkHttpClient.fromEnv(), props.ai().model());
        }
        log.info("Captions: offline templates (set AI_PROVIDER=claude to use the Claude API)");
        return new TemplateCaptionGenerator();
    }

    @Bean
    SocialPublisher socialPublisher() {
        return new FakeSocialPublisher();
    }
}
