package com.prepforge.repository;

import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ProblemSearchResultResponse;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Executes user-scoped PostgreSQL weighted full-text search queries using {@code search_vector}
 * and {@code websearch_to_tsquery('english', ?)}, batch-loading topics without N+1 queries.
 */
@Repository
public class ProblemSearchRepository {

    private static final String COUNT_SQL = """
            SELECT COUNT(*)
            FROM problems p
            WHERE p.user_id = ?
              AND p.search_vector @@ websearch_to_tsquery('english', ?)
            """;

    private static final String SEARCH_SQL = """
            SELECT p.id, p.leetcode_number, p.title, p.url, p.difficulty, p.status,
                   p.notes, p.solved_at, p.created_at, p.updated_at,
                   ts_rank(p.search_vector, websearch_to_tsquery('english', ?)) AS rank
            FROM problems p
            WHERE p.user_id = ?
              AND p.search_vector @@ websearch_to_tsquery('english', ?)
            ORDER BY rank DESC, p.updated_at DESC, p.id DESC
            LIMIT ? OFFSET ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public ProblemSearchRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PagedResponse<ProblemSearchResultResponse> search(Long userId, String query, int page, int size) {
        Long totalObj = jdbcTemplate.queryForObject(COUNT_SQL, Long.class, userId, query);
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return new PagedResponse<>(List.of(), page, size, 0L, 0);
        }

        int offset = page * size;
        List<RawRow> rows = jdbcTemplate.query(
                SEARCH_SQL,
                (rs, rowNum) -> new RawRow(
                        rs.getLong("id"),
                        (Integer) rs.getObject("leetcode_number"),
                        rs.getString("title"),
                        rs.getString("url"),
                        Difficulty.valueOf(rs.getString("difficulty")),
                        ProblemStatus.valueOf(rs.getString("status")),
                        rs.getString("notes"),
                        toInstant(rs.getTimestamp("solved_at")),
                        toInstant(rs.getTimestamp("created_at")),
                        toInstant(rs.getTimestamp("updated_at")),
                        rs.getDouble("rank")
                ),
                query, userId, query, size, offset
        );

        Map<Long, List<String>> topicsByProblem = loadTopics(rows.stream().map(RawRow::id).toList());
        List<ProblemSearchResultResponse> items = rows.stream()
                .map(r -> new ProblemSearchResultResponse(
                        r.id(),
                        r.leetcodeNumber(),
                        r.title(),
                        r.url(),
                        r.difficulty(),
                        r.status(),
                        topicsByProblem.getOrDefault(r.id(), List.of()),
                        r.notes(),
                        r.solvedAt(),
                        r.createdAt(),
                        r.updatedAt(),
                        r.rank()
                ))
                .toList();

        int totalPages = (int) Math.ceil((double) total / size);
        return new PagedResponse<>(items, page, size, total, totalPages);
    }

    private Map<Long, List<String>> loadTopics(List<Long> problemIds) {
        if (problemIds.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(",", Collections.nCopies(problemIds.size(), "?"));
        String sql = "SELECT problem_id, topic FROM problem_topics WHERE problem_id IN ("
                + placeholders + ") ORDER BY LOWER(topic), topic";

        Map<Long, List<String>> result = new HashMap<>();
        jdbcTemplate.query(
                sql,
                rs -> {
                    long problemId = rs.getLong("problem_id");
                    String topic = rs.getString("topic");
                    result.computeIfAbsent(problemId, k -> new ArrayList<>()).add(topic);
                },
                problemIds.toArray()
        );
        return result;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record RawRow(
            Long id,
            Integer leetcodeNumber,
            String title,
            String url,
            Difficulty difficulty,
            ProblemStatus status,
            String notes,
            Instant solvedAt,
            Instant createdAt,
            Instant updatedAt,
            double rank
    ) {
    }
}
