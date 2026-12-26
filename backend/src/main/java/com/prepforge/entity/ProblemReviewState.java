package com.prepforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Tracks the SM-2 spaced-repetition state for a single {@link Problem} (1-to-1 shared primary key).
 */
@Entity
@Table(
        name = "problem_review_states",
        indexes = {
                @Index(name = "idx_review_states_user_next_review", columnList = "user_id, next_review_at")
        }
)
public class ProblemReviewState {

    public static final double DEFAULT_EASE_FACTOR = 2.5;

    @Id
    @Column(name = "problem_id")
    private Long problemId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "problem_id")
    private Problem problem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private int repetitions;

    @Column(name = "interval_days", nullable = false)
    private int intervalDays;

    @Column(name = "ease_factor", nullable = false)
    private double easeFactor = DEFAULT_EASE_FACTOR;

    @Column(name = "next_review_at", nullable = false)
    private Instant nextReviewAt;

    @Column(name = "last_reviewed_at")
    private Instant lastReviewedAt;

    @Column(name = "last_quality")
    private Integer lastQuality;

    protected ProblemReviewState() {
        // Required by JPA
    }

    public ProblemReviewState(Problem problem, User user, Instant nextReviewAt) {
        this.problem = problem;
        this.user = user;
        this.repetitions = 0;
        this.intervalDays = 0;
        this.easeFactor = DEFAULT_EASE_FACTOR;
        this.nextReviewAt = nextReviewAt.truncatedTo(ChronoUnit.MICROS);
    }

    public void applyReview(
            int repetitions,
            int intervalDays,
            double easeFactor,
            Instant nextReviewAt,
            Instant reviewedAt,
            int quality
    ) {
        this.repetitions = repetitions;
        this.intervalDays = intervalDays;
        this.easeFactor = easeFactor;
        this.nextReviewAt = nextReviewAt.truncatedTo(ChronoUnit.MICROS);
        this.lastReviewedAt = reviewedAt.truncatedTo(ChronoUnit.MICROS);
        this.lastQuality = quality;
    }

    public Long getProblemId() {
        return problemId;
    }

    public Problem getProblem() {
        return problem;
    }

    public User getUser() {
        return user;
    }

    public int getRepetitions() {
        return repetitions;
    }

    public int getIntervalDays() {
        return intervalDays;
    }

    public double getEaseFactor() {
        return easeFactor;
    }

    public Instant getNextReviewAt() {
        return nextReviewAt;
    }

    public Instant getLastReviewedAt() {
        return lastReviewedAt;
    }

    public Integer getLastQuality() {
        return lastQuality;
    }
}
