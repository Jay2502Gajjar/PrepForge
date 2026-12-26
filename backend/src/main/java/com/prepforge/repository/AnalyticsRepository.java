package com.prepforge.repository;

import com.prepforge.dto.AnalyticsOverviewResponse;
import com.prepforge.dto.TopicWeaknessResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/**
 * Executes strictly user-scoped native PostgreSQL analytics aggregations without loading rows into Java memory.
 */
@Repository
public class AnalyticsRepository {

    private static final String PROBLEM_COUNTS_SQL = """
            SELECT COUNT(*) AS total,
                   COUNT(*) FILTER (WHERE status = 'SOLVED') AS solved,
                   COUNT(*) FILTER (WHERE status = 'REVISION') AS revision,
                   COUNT(*) FILTER (WHERE status = 'UNSOLVED') AS unsolved
            FROM problems
            WHERE user_id = ?
            """;

    private static final String DUE_COUNT_SQL = """
            SELECT COUNT(*)
            FROM problem_review_states
            WHERE user_id = ? AND next_review_at <= now()
            """;

    private static final String STREAK_SQL = """
            WITH review_days AS (
                SELECT DISTINCT (reviewed_at AT TIME ZONE 'UTC')::date AS review_day
                FROM review_logs
                WHERE user_id = ?
            ),
            numbered AS (
                SELECT review_day,
                       review_day + (ROW_NUMBER() OVER (ORDER BY review_day DESC))::int AS grp
                FROM review_days
            ),
            anchor AS (
                SELECT review_day, grp
                FROM numbered
                WHERE review_day IN (
                    (now() AT TIME ZONE 'UTC')::date,
                    (now() AT TIME ZONE 'UTC')::date - 1
                )
                ORDER BY review_day DESC
                LIMIT 1
            )
            SELECT COALESCE(
                (SELECT COUNT(*)::int FROM numbered n JOIN anchor a ON n.grp = a.grp),
                0
            )
            """;

    private static final String RETENTION_30D_SQL = """
            SELECT COUNT(*) AS total_reviews,
                   COUNT(*) FILTER (WHERE quality >= 3) AS passed_reviews
            FROM review_logs
            WHERE user_id = ?
              AND reviewed_at >= now() - INTERVAL '30 days'
            """;

    private static final String WEAKEST_TOPICS_SQL = """
            WITH topic_problems AS (
                SELECT LOWER(pt.topic) AS topic_key,
                       MIN(pt.topic) AS display_topic,
                       pt.problem_id,
                       p.status
                FROM problem_topics pt
                JOIN problems p ON p.id = pt.problem_id
                WHERE p.user_id = ?
                GROUP BY LOWER(pt.topic), pt.problem_id, p.status
            )
            SELECT tp.display_topic AS topic,
                   COUNT(DISTINCT tp.problem_id) AS problem_count,
                   COUNT(rl.id) AS review_count,
                   ROUND(AVG(rl.quality)::numeric, 2) AS avg_quality,
                   COUNT(DISTINCT CASE WHEN prs.next_review_at <= now() THEN tp.problem_id END) AS due_count,
                   COUNT(DISTINCT CASE WHEN tp.status = 'REVISION' THEN tp.problem_id END) AS revision_count
            FROM topic_problems tp
            LEFT JOIN review_logs rl ON rl.problem_id = tp.problem_id AND rl.user_id = ?
            LEFT JOIN problem_review_states prs ON prs.problem_id = tp.problem_id AND prs.user_id = ?
            GROUP BY tp.topic_key, tp.display_topic
            ORDER BY AVG(rl.quality) ASC NULLS LAST,
                     revision_count DESC,
                     due_count DESC,
                     problem_count DESC,
                     tp.display_topic ASC
            LIMIT 5
            """;

    private final JdbcTemplate jdbcTemplate;

    public AnalyticsRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public AnalyticsOverviewResponse fetchOverview(Long userId) {
        long[] counts = jdbcTemplate.queryForObject(
                PROBLEM_COUNTS_SQL,
                (rs, rowNum) -> new long[]{
                        rs.getLong("total"),
                        rs.getLong("solved"),
                        rs.getLong("revision"),
                        rs.getLong("unsolved")
                },
                userId
        );
        if (counts == null) {
            counts = new long[]{0L, 0L, 0L, 0L};
        }

        Long dueObj = jdbcTemplate.queryForObject(DUE_COUNT_SQL, Long.class, userId);
        long dueCount = dueObj != null ? dueObj : 0L;

        Integer streakObj = jdbcTemplate.queryForObject(STREAK_SQL, Integer.class, userId);
        int streakDays = streakObj != null ? streakObj : 0;

        long[] retention = jdbcTemplate.queryForObject(
                RETENTION_30D_SQL,
                (rs, rowNum) -> new long[]{
                        rs.getLong("total_reviews"),
                        rs.getLong("passed_reviews")
                },
                userId
        );
        long reviews30d = retention != null ? retention[0] : 0L;
        Double retentionRate = reviews30d == 0L
                ? null
                : Math.round((retention[1] * 10000.0) / reviews30d) / 100.0;

        List<TopicWeaknessResponse> weakestTopics = jdbcTemplate.query(
                WEAKEST_TOPICS_SQL,
                (rs, rowNum) -> {
                    BigDecimal avg = rs.getBigDecimal("avg_quality");
                    return new TopicWeaknessResponse(
                            rs.getString("topic"),
                            rs.getLong("problem_count"),
                            rs.getLong("review_count"),
                            avg != null ? avg.doubleValue() : null,
                            rs.getLong("due_count")
                    );
                },
                userId, userId, userId
        );

        return new AnalyticsOverviewResponse(
                counts[0],
                counts[1],
                counts[2],
                counts[3],
                dueCount,
                streakDays,
                reviews30d,
                retentionRate,
                weakestTopics
        );
    }
}
