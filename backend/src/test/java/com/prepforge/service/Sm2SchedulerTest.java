package com.prepforge.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class Sm2SchedulerTest {

    private static final Instant NOW = Instant.parse("2026-12-26T06:00:00.123456789Z");
    private static final Instant NOW_MICROS = Instant.parse("2026-12-26T06:00:00.123456Z");

    @Test
    void progressionFollowsOneSixThenRoundIntervalTimesEaseFactor() {
        Sm2Scheduler.Sm2Result first = Sm2Scheduler.schedule(0, 0, 2.5, 5, NOW);
        assertThat(first.repetitions()).isEqualTo(1);
        assertThat(first.intervalDays()).isEqualTo(1);
        assertThat(first.easeFactor()).isCloseTo(2.6, within(1e-9));
        assertThat(first.nextReviewAt()).isEqualTo(NOW_MICROS.plus(1, ChronoUnit.DAYS));

        Sm2Scheduler.Sm2Result second = Sm2Scheduler.schedule(
                first.repetitions(), first.intervalDays(), first.easeFactor(), 4, NOW
        );
        assertThat(second.repetitions()).isEqualTo(2);
        assertThat(second.intervalDays()).isEqualTo(6);
        assertThat(second.easeFactor()).isCloseTo(2.6, within(1e-9));
        assertThat(second.nextReviewAt()).isEqualTo(NOW_MICROS.plus(6, ChronoUnit.DAYS));

        Sm2Scheduler.Sm2Result third = Sm2Scheduler.schedule(
                second.repetitions(), second.intervalDays(), second.easeFactor(), 4, NOW
        );
        assertThat(third.repetitions()).isEqualTo(3);
        assertThat(third.intervalDays()).isEqualTo((int) Math.round(6 * 2.6));
        assertThat(third.easeFactor()).isCloseTo(2.6, within(1e-9));
        assertThat(third.nextReviewAt()).isEqualTo(NOW_MICROS.plus(16, ChronoUnit.DAYS));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void failedRecallResetsRepetitionsAndSetsIntervalToOneDay(int quality) {
        Sm2Scheduler.Sm2Result result = Sm2Scheduler.schedule(4, 30, 2.5, quality, NOW);

        assertThat(result.repetitions()).isEqualTo(0);
        assertThat(result.intervalDays()).isEqualTo(1);
        assertThat(result.easeFactor()).isLessThan(2.5);
        assertThat(result.easeFactor()).isGreaterThanOrEqualTo(Sm2Scheduler.MIN_EASE_FACTOR);
        assertThat(result.nextReviewAt()).isEqualTo(NOW_MICROS.plus(1, ChronoUnit.DAYS));
    }

    @Test
    void easeFactorFloorsAtMinimum() {
        double ef = Sm2Scheduler.DEFAULT_EASE_FACTOR;
        for (int i = 0; i < 10; i++) {
            Sm2Scheduler.Sm2Result result = Sm2Scheduler.schedule(0, 1, ef, 0, NOW);
            ef = result.easeFactor();
        }
        assertThat(ef).isEqualTo(Sm2Scheduler.MIN_EASE_FACTOR);
    }

    @Test
    void qualityThreeStillAdvancesAndLowersEaseFactor() {
        Sm2Scheduler.Sm2Result result = Sm2Scheduler.schedule(0, 0, 2.5, 3, NOW);

        assertThat(result.repetitions()).isEqualTo(1);
        assertThat(result.intervalDays()).isEqualTo(1);
        assertThat(result.easeFactor()).isCloseTo(2.36, within(1e-9));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 6, 100})
    void outOfRangeQualityThrowsIllegalArgumentException(int quality) {
        assertThatThrownBy(() -> Sm2Scheduler.schedule(0, 0, 2.5, quality, NOW))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Quality must be between 0 and 5");
    }
}
