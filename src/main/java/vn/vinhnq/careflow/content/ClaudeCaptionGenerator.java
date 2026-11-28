package vn.vinhnq.careflow.content;

import java.util.List;
import java.util.stream.Collectors;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * Writes captions with the Claude API. Structured outputs make the reply a typed object,
 * so there is no JSON to parse by hand and no caption for a platform nobody asked for.
 */
class ClaudeCaptionGenerator implements CaptionGenerator {

    private static final String SYSTEM = """
            Bạn viết nội dung mạng xã hội tiếng Việt cho một phòng khám thẩm mỹ.
            Quy tắc bắt buộc:
            - Không cam kết kết quả ("khỏi hẳn", "100%", "vĩnh viễn") và không so sánh với cơ sở khác.
            - Không đưa thông tin y khoa không có trong brief.
            - Giọng thân thiện, rõ ràng, kết thúc bằng lời mời đặt lịch.
            - Mỗi nền tảng một caption riêng, đúng độ dài và phong cách của nền tảng đó.
            """;

    record GeneratedCaption(
            @JsonPropertyDescription("Platform name, exactly as given in the request") String platform,
            @JsonPropertyDescription("Caption text in Vietnamese") String text,
            @JsonPropertyDescription("3 to 5 hashtags, each starting with #") List<String> hashtags) {
    }

    record GeneratedCaptions(List<GeneratedCaption> captions) {
    }

    private final AnthropicClient client;
    private final String model;

    ClaudeCaptionGenerator(AnthropicClient client, String model) {
        this.client = client;
        this.model = model;
    }

    @Override
    public String name() {
        return "claude:" + model;
    }

    @Override
    public List<Caption> generate(String brief, List<Platform> platforms) {
        String targets = platforms.stream()
                .map(p -> p.name() + " (tối đa " + p.maxChars + " ký tự)")
                .collect(Collectors.joining(", "));

        StructuredMessageCreateParams<GeneratedCaptions> params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(16000L)
                .system(SYSTEM)
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                .outputConfig(GeneratedCaptions.class)
                .addUserMessage("Brief: " + brief + "\nViết caption cho các nền tảng: " + targets)
                .build();

        StructuredMessage<GeneratedCaptions> response = client.messages().create(params);
        if (response.stopReason().filter(r -> r.equals(StopReason.REFUSAL)).isPresent()) {
            throw new IllegalStateException("AI declined this brief; please rewrite it");
        }

        List<GeneratedCaption> generated = response.content().stream()
                .flatMap(block -> block.text().stream())
                .flatMap(typed -> typed.text().captions().stream())
                .toList();

        return platforms.stream()
                .map(p -> generated.stream()
                        .filter(g -> p.name().equalsIgnoreCase(g.platform()))
                        .findFirst()
                        .map(g -> new Caption(p, g.text(), g.hashtags() == null ? List.of() : g.hashtags()))
                        .orElseThrow(() -> new IllegalStateException("AI returned no caption for " + p)))
                .toList();
    }
}
