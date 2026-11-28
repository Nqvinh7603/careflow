package vn.vinhnq.careflow.content;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.vinhnq.careflow.common.JobLock;
import vn.vinhnq.careflow.common.NotFoundException;

/**
 * Content flow: the AI writes a DRAFT per platform, a marketer edits and APPROVES it with a
 * publish time, and the publisher job posts it when that time comes. Nothing the AI writes
 * is posted without a human approving it.
 */
@Service
public class ContentService {

    private final JdbcClient jdbc;
    private final CaptionGenerator generator;
    private final SocialPublisher publisher;
    private final JobLock lock;

    public ContentService(JdbcClient jdbc, CaptionGenerator generator, SocialPublisher publisher, JobLock lock) {
        this.jdbc = jdbc;
        this.generator = generator;
        this.publisher = publisher;
        this.lock = lock;
    }

    public record Post(long id, String brief, Platform platform, String caption, String hashtags,
                       String generatedBy, String status, Instant scheduledAt, Instant publishedAt,
                       String externalPostId) {
    }

    /** Calls the AI outside any transaction, then saves the drafts in one. */
    public List<Long> draft(String brief, List<Platform> platforms) {
        if (platforms.isEmpty()) {
            throw new IllegalArgumentException("choose at least one platform");
        }
        List<CaptionGenerator.Caption> captions = generator.generate(brief, platforms.stream().distinct().toList());
        return captions.stream()
                .map(c -> jdbc.sql("""
                                INSERT INTO content_posts (brief, platform, caption, hashtags, generated_by)
                                VALUES (:brief, :platform, :caption, :hashtags, :by)
                                RETURNING id
                                """)
                        .param("brief", brief)
                        .param("platform", c.platform().name())
                        .param("caption", c.text())
                        .param("hashtags", String.join(" ", c.hashtags()))
                        .param("by", generator.name())
                        .query(Long.class)
                        .single())
                .toList();
    }

    @Transactional
    public void edit(long id, String caption, String hashtags) {
        requireStatus(id, "DRAFT");
        jdbc.sql("UPDATE content_posts SET caption = :caption, hashtags = :hashtags WHERE id = :id")
                .param("caption", caption)
                .param("hashtags", hashtags == null ? "" : hashtags)
                .param("id", id)
                .update();
    }

    @Transactional
    public void approve(long id, Instant publishAt) {
        requireStatus(id, "DRAFT");
        jdbc.sql("UPDATE content_posts SET status = 'APPROVED', scheduled_at = :at WHERE id = :id")
                .param("at", Timestamp.from(publishAt == null ? Instant.now() : publishAt))
                .param("id", id)
                .update();
    }

    @Transactional
    public void reject(long id) {
        requireStatus(id, "DRAFT");
        jdbc.sql("UPDATE content_posts SET status = 'REJECTED' WHERE id = :id").param("id", id).update();
    }

    /** Publishes approved posts whose time has come. Returns how many were published. */
    @Transactional
    public int publishDue() {
        if (!lock.tryLock("content-publisher")) {
            return 0;
        }
        List<Post> due = jdbc.sql("""
                        SELECT * FROM content_posts
                        WHERE status = 'APPROVED' AND scheduled_at <= now()
                        ORDER BY scheduled_at
                        LIMIT 20
                        FOR UPDATE SKIP LOCKED
                        """)
                .query((rs, i) -> map(rs))
                .list();
        for (Post post : due) {
            String externalId = publisher.publish(post.platform(), post.caption(), post.hashtags());
            jdbc.sql("""
                            UPDATE content_posts SET status = 'PUBLISHED', published_at = now(), external_post_id = :ext
                            WHERE id = :id
                            """)
                    .param("ext", externalId)
                    .param("id", post.id())
                    .update();
        }
        return due.size();
    }

    public List<Post> recent() {
        return jdbc.sql("SELECT * FROM content_posts ORDER BY id DESC LIMIT 50")
                .query((rs, i) -> map(rs))
                .list();
    }

    private void requireStatus(long id, String expected) {
        String status = jdbc.sql("SELECT status FROM content_posts WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(String.class)
                .optional()
                .orElseThrow(() -> new NotFoundException("post " + id + " not found"));
        if (!status.equals(expected)) {
            throw new IllegalStateException("post " + id + " is " + status + ", expected " + expected);
        }
    }

    private static Post map(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Post(rs.getLong("id"), rs.getString("brief"), Platform.valueOf(rs.getString("platform")),
                rs.getString("caption"), rs.getString("hashtags"), rs.getString("generated_by"),
                rs.getString("status"),
                Optional.ofNullable(rs.getTimestamp("scheduled_at")).map(Timestamp::toInstant).orElse(null),
                Optional.ofNullable(rs.getTimestamp("published_at")).map(Timestamp::toInstant).orElse(null),
                rs.getString("external_post_id"));
    }
}
