package com.prepforge.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Pure, stateless implementation of the SuperMemo 2 (SM-2) spaced-repetition algorithm.
 */
public final class Sm2Scheduler {

    public static final int MIN_QUALITY = 0;
    public static final int MAX_QUALITY = 5;
    public static final double DEFAULT_EASE_FACTOR = 2.5;
    public static final double MIN_EASE_FACTOR = 1.3;

    private Sm2Scheduler() {
    }

    /**
     * Result of applying a single SM-2 review score.
     */
    public record Sm2Result(
            int repetitions,
            int intervalDays,
            double easeFactor,
            Instant nextReviewAt
    ) {
    }

    /**
     * Computes the next SM-2 state for a review performed at {@code now}.
     *
     * @param repetitions  previous consecutive successful recalls ({@code >= 0})
     * @param intervalDays previous interval in days ({@code >= 0})
     * @param easeFactor   previous ease factor (floored at {@code 1.3})
     * @param quality      recall quality score ({@code 0..5})
     * @param now          review timestamp (truncated to microseconds)
     * @return updated SM-2 state and {@code nextReviewAt}
     */
    public static Sm2Result schedule(
            int repetitions,
            int intervalDays,
            double easeFactor,
            int quality,
            Instant now
    ) {
        if (quality < MIN_QUALITY || quality > MAX_QUALITY) {
            throw new IllegalArgumentException(
                    "Quality must be between " + MIN_QUALITY + " and " + MAX_QUALITY
            );
        }
        if (repetitions < 0) {
            throw new IllegalArgumentException("Repetitions must not be negative");
        }
        if (intervalDays < 0) {
            throw new IllegalArgumentException("Interval days must not be negative");
        }
        if (now == null) {
            throw new IllegalArgumentException("Review timestamp must not be null");
        }

        Instant truncatedNow = now.truncatedTo(ChronoUnit.MICROS);
        int nextRepetitions;
        int nextIntervalDays;

        if (quality < 3) {
            nextRepetitions = 0;
            nextIntervalDays = 1;
        } else {
            if (repetitions == 0) {
                nextIntervalDays = 1;
            } else if (repetitions == 1) {
                nextIntervalDays = 6;
            } else {
                nextIntervalDays = Math.max(1, (int) Math.round(intervalDays * easeFactor));
            }
            nextRepetitions = repetitions + 1;
        }

        int qualityDiff = MAX_QUALITY - quality;
        double updatedEase = easeFactor + (0.1 - qualityDiff * (0.08 + qualityDiff * 0.02));
        double nextEaseFactor = Math.max(MIN_EASE_FACTOR, updatedEase);

        Instant nextReviewAt = truncatedNow.plus(nextIntervalDays, ChronoUnit.DAYS);
        return new Sm2Result(nextRepetitions, nextIntervalDays, nextEaseFactor, nextReviewAt);
    }
}
