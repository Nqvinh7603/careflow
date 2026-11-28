package vn.vinhnq.careflow.dashboard;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Campaign results per marketing channel (utm_source): from lead to visit to revenue. */
@RestController
public class DashboardController {

    private final JdbcClient jdbc;

    public DashboardController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record ChannelStats(
            String channel,
            long leads,
            long contacted,
            BigDecimal avgFirstResponseMinutes,
            long booked,
            long arrived,
            long revenue,
            double bookingRate,
            double showUpRate) {
    }

    @GetMapping("/api/dashboard/channels")
    public List<ChannelStats> channels(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        Instant end = to == null ? Instant.now() : to;
        Instant start = from == null ? end.minus(Duration.ofDays(30)) : from;

        // Appointments are rolled up per lead first, so a lead with two visits is counted once.
        return jdbc.sql("""
                        WITH per_lead AS (
                            SELECT l.id, l.utm_source, l.created_at, l.first_contacted_at,
                                   count(a.id) > 0                                                AS booked,
                                   coalesce(bool_or(a.status IN ('ARRIVED', 'DONE')), false)     AS arrived,
                                   coalesce(sum(a.revenue) FILTER (WHERE a.status = 'DONE'), 0)   AS revenue
                            FROM leads l
                            LEFT JOIN appointments a ON a.lead_id = l.id AND a.status <> 'CANCELLED'
                            WHERE l.created_at >= :start AND l.created_at < :end
                            GROUP BY l.id)
                        SELECT utm_source                                                        AS channel,
                               count(*)                                                          AS leads,
                               count(first_contacted_at)                                         AS contacted,
                               round(avg(extract(epoch FROM first_contacted_at - created_at) / 60)::numeric, 1)
                                                                                                 AS avg_first_response_minutes,
                               count(*) FILTER (WHERE booked)                                    AS booked,
                               count(*) FILTER (WHERE arrived)                                   AS arrived,
                               sum(revenue)                                                      AS revenue
                        FROM per_lead
                        GROUP BY utm_source
                        ORDER BY revenue DESC, leads DESC
                        """)
                .param("start", Timestamp.from(start))
                .param("end", Timestamp.from(end))
                .query((rs, i) -> {
                    long leads = rs.getLong("leads");
                    long booked = rs.getLong("booked");
                    long arrived = rs.getLong("arrived");
                    return new ChannelStats(
                            rs.getString("channel"), leads, rs.getLong("contacted"),
                            rs.getBigDecimal("avg_first_response_minutes"), booked, arrived,
                            rs.getLong("revenue"),
                            ratio(booked, leads), ratio(arrived, booked));
                })
                .list();
    }

    private static double ratio(long part, long whole) {
        return whole == 0 ? 0 : Math.round(part * 1000.0 / whole) / 10.0;
    }
}
