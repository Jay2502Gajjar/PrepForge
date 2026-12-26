package com.prepforge.dto;

import java.util.List;

/**
 * User-scoped SQL analytics summary returned by {@code GET /api/analytics/overview}.
 */
public record AnalyticsOverviewResponse(
        long totalProblems,
        long solvedCount,
        long revisionCount,
        long unsolvedCount,
        long dueReviewCount,
        int currentStreakDays,
        long reviewsLast30Days,
        Double retentionRate30Days,
        List<TopicWeaknessResponse> weakestTopics
) {
}
