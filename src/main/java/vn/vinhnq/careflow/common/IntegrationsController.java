package vn.vinhnq.careflow.common;

import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anthropic.client.AnthropicClient;

/** Tells the screen which integrations call the real service and which are simulated. */
@RestController
public class IntegrationsController {

    private final CareflowProperties props;
    private final ObjectProvider<AnthropicClient> claude;

    public IntegrationsController(CareflowProperties props, ObjectProvider<AnthropicClient> claude) {
        this.props = props;
        this.claude = claude;
    }

    public record Integration(String key, String name, String mode, String detail) {
    }

    @GetMapping("/api/integrations")
    public List<Integration> integrations() {
        boolean ai = claude.getIfAvailable() != null;
        boolean facebook = props.facebook().live();
        boolean zns = props.zalo().live();
        return List.of(
                new Integration("claude", "Claude API", mode(ai),
                        ai ? "Phân loại lead và viết caption bằng " + props.ai().model()
                                : "Chưa có API key: dùng luật từ khoá và mẫu caption"),
                new Integration("facebook-lead-ads", "Facebook Lead Ads", mode(facebook),
                        facebook ? "Đọc lead qua Graph API" : "Webhook thật, dữ liệu lead giả lập"),
                new Integration("facebook-page", "Đăng bài Facebook Page", mode(facebook),
                        facebook ? "Đăng qua Graph API /{page-id}/feed" : "Giả lập, trả về id bài viết"),
                new Integration("zalo-oa-form", "Zalo OA form", "live",
                        "Webhook user_submit_info có kiểm chữ ký"),
                new Integration("zns", "Zalo ZNS", mode(zns),
                        zns ? "Gửi qua ZNS API" : "Giả lập; SĐT đuôi 9 sẽ lỗi để thấy chuyển SMS"),
                new Integration("sms", "SMS", "simulated", "Giả lập"),
                new Integration("social-other", "Instagram, Threads, TikTok, YouTube Shorts", "simulated", "Giả lập"));
    }

    private static String mode(boolean live) {
        return live ? "live" : "simulated";
    }
}
