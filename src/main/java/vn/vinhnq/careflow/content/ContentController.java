package vn.vinhnq.careflow.content;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ContentController {

    private final ContentService content;

    public ContentController(ContentService content) {
        this.content = content;
    }

    public record DraftRequest(@NotBlank String brief, @NotEmpty List<Platform> platforms) {
    }

    public record EditRequest(@NotBlank String caption, String hashtags) {
    }

    public record ApproveRequest(Instant publishAt) {
    }

    @PostMapping("/api/content/drafts")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, List<Long>> draft(@Validated @RequestBody DraftRequest request) {
        return Map.of("postIds", content.draft(request.brief(), request.platforms()));
    }

    @GetMapping("/api/content")
    public List<ContentService.Post> recent() {
        return content.recent();
    }

    @PutMapping("/api/content/{id}")
    public void edit(@PathVariable long id, @Validated @RequestBody EditRequest request) {
        content.edit(id, request.caption(), request.hashtags());
    }

    @PostMapping("/api/content/{id}/approve")
    public void approve(@PathVariable long id, @RequestBody(required = false) ApproveRequest request) {
        content.approve(id, request == null ? null : request.publishAt());
    }

    @PostMapping("/api/content/{id}/reject")
    public void reject(@PathVariable long id) {
        content.reject(id);
    }
}
