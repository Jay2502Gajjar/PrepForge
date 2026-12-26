package com.prepforge.dto;

/**
 * Per-topic weakness metric returned inside {@link AnalyticsOverviewResponse}.
 */
public record TopicWeaknessResponse(
        String topic,
        long problemCount,
        long reviewCount,
        Double avgQuality,
        long dueCount
) {
}
