package vn.vinhnq.careflow.content;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.anthropic.client.AnthropicClient;

import vn.vinhnq.careflow.common.CareflowProperties;

@Configuration
class ContentConfig {

    private static final Logger log = LoggerFactory.getLogger(ContentConfig.class);

    @Bean
    CaptionGenerator captionGenerator(ObjectProvider<AnthropicClient> claude, CareflowProperties props) {
        AnthropicClient client = claude.getIfAvailable();
        if (client != null) {
            log.info("Captions: Claude API, model {}", props.ai().model());
            return new ClaudeCaptionGenerator(client, props.ai().model());
        }
        log.info("Captions: offline templates (set AI_PROVIDER=claude to use the Claude API)");
        return new TemplateCaptionGenerator();
    }
}
