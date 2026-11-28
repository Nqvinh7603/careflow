package vn.vinhnq.careflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;

class ClaudeRequestShapeTest {

    record Out(List<String> items) {
    }

    @Test
    void effortSurvivesTheStructuredOutputConfig() {
        var params = MessageCreateParams.builder()
                .model("claude-opus-5-5")
                .maxTokens(1000L)
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                .outputConfig(Out.class)
                .addUserMessage("hi")
                .build();
        String config = params.rawParams().outputConfig().orElseThrow().toString();
        assertThat(config).contains("low").contains("json_schema");
    }
}
