package vn.vinhnq.careflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import vn.vinhnq.careflow.content.ContentService;
import vn.vinhnq.careflow.content.Platform;
import vn.vinhnq.careflow.dashboard.DashboardController;
import vn.vinhnq.careflow.dashboard.DashboardController.ChannelStats;

class ContentAndDashboardTest extends IntegrationTest {

    @Autowired
    ContentService content;
    @Autowired
    DashboardController dashboard;

    @Test
    void onlyApprovedPostsWhoseTimeHasComeArePublished() {
        List<Long> ids = content.draft("Ưu đãi trị mụn 30% tháng 12", List.of(Platform.FACEBOOK, Platform.TIKTOK,
                Platform.ZALO_OA));
        assertThat(ids).hasSize(3);

        content.approve(ids.get(0), Instant.now().minusSeconds(1));
        content.approve(ids.get(1), Instant.now().plus(Duration.ofHours(2)));

        assertThat(content.publishDue()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT status FROM content_posts ORDER BY id").query(String.class).list())
                .containsExactly("PUBLISHED", "APPROVED", "DRAFT");
        assertThat(jdbc.sql("SELECT external_post_id FROM content_posts WHERE id = :id").param("id", ids.get(0))
                .query(String.class).single()).as("Facebook posts go through the (simulated) Graph API").startsWith("page_");
    }

    @Test
    void tikTokCaptionsRespectThePlatformLength() {
        String longBrief = "Liệu trình trẻ hoá da ".repeat(20);
        content.draft(longBrief, List.of(Platform.TIKTOK));
        assertThat(jdbc.sql("SELECT length(caption) FROM content_posts").query(Integer.class).single())
                .isLessThanOrEqualTo(Platform.TIKTOK.maxChars);
    }

    @Test
    void aPublishedPostCannotBeEditedOrApprovedAgain() {
        long id = content.draft("Brief", List.of(Platform.FACEBOOK)).getFirst();
        content.approve(id, Instant.now().minusSeconds(1));
        content.publishDue();

        assertThatThrownBy(() -> content.edit(id, "new caption", null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> content.approve(id, null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void dashboardCountsEachLeadOnceAndOnlyFinishedRevenue() {
        jdbc.sql("""
                INSERT INTO leads (id, source_event_id, full_name, phone, utm_source, created_at, first_contacted_at) VALUES
                    (1, 'a', 'A', '0900000001', 'facebook', now() - interval '2 days', now() - interval '2 days' + interval '10 minutes'),
                    (2, 'b', 'B', '0900000002', 'facebook', now() - interval '2 days', now() - interval '2 days' + interval '20 minutes'),
                    (3, 'c', 'C', '0900000003', 'facebook', now() - interval '2 days', NULL),
                    (4, 'd', 'D', '0900000004', 'tiktok',   now() - interval '1 day',  now() - interval '1 day' + interval '5 minutes'),
                    (5, 'e', 'E', '0900000005', 'tiktok',   now() - interval '60 days', NULL)
                """).update();
        jdbc.sql("""
                INSERT INTO appointments (lead_id, scheduled_at, status, revenue) VALUES
                    (1, now() - interval '1 day', 'DONE', 2000000),
                    (1, now() + interval '5 days', 'BOOKED', 0),
                    (2, now() - interval '1 day', 'NO_SHOW', 0),
                    (4, now() - interval '1 day', 'CANCELLED', 0)
                """).update();

        List<ChannelStats> stats = dashboard.channels(null, null);

        ChannelStats facebook = stats.stream().filter(s -> s.channel().equals("facebook")).findFirst().orElseThrow();
        assertThat(facebook.leads()).isEqualTo(3);
        assertThat(facebook.contacted()).isEqualTo(2);
        assertThat(facebook.avgFirstResponseMinutes()).isEqualByComparingTo("15.0");
        assertThat(facebook.booked()).isEqualTo(2);
        assertThat(facebook.arrived()).isEqualTo(1);
        assertThat(facebook.revenue()).isEqualTo(2_000_000);
        assertThat(facebook.showUpRate()).isEqualTo(50.0);

        ChannelStats tiktok = stats.stream().filter(s -> s.channel().equals("tiktok")).findFirst().orElseThrow();
        assertThat(tiktok.leads()).as("the 60-day-old lead is outside the default 30 days").isEqualTo(1);
        assertThat(tiktok.booked()).as("a cancelled appointment is not a booking").isZero();
    }

    @Test
    void dailySeriesHasOneRowPerDayIncludingEmptyDays() {
        jdbc.sql("""
                INSERT INTO leads (source_event_id, full_name, phone, utm_source, created_at) VALUES
                    ('a', 'A', '0900000001', 'facebook', now()),
                    ('b', 'B', '0900000002', 'facebook', now() - interval '3 days')
                """).update();

        var days = dashboard.daily(7);

        assertThat(days).hasSize(7);
        assertThat(days.stream().mapToLong(DashboardController.Day::leads).sum()).isEqualTo(2);
        assertThat(days.getLast().leads()).isEqualTo(1);
    }

    @Test
    void summaryAddsUpTheChannels() {
        jdbc.sql("""
                INSERT INTO leads (source_event_id, full_name, phone, utm_source, created_at, first_contacted_at) VALUES
                    ('a', 'A', '0900000001', 'facebook', now() - interval '1 hour', now() - interval '50 minutes'),
                    ('b', 'B', '0900000002', 'tiktok', now() - interval '1 hour', now() - interval '30 minutes'),
                    ('c', 'C', '0900000003', 'tiktok', now() - interval '1 hour', NULL)
                """).update();

        var summary = dashboard.summary(null, null);

        assertThat(summary.leads()).isEqualTo(3);
        assertThat(summary.contacted()).isEqualTo(2);
        assertThat(summary.avgFirstResponseMinutes()).isEqualByComparingTo("20.0");
        assertThat(summary.overdueNow()).isEqualTo(1);
    }
}
