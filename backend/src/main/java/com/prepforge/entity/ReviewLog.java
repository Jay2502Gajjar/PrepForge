package com.prepforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Immutable audit record appended on every spaced-repetition review submission.
 */
@Entity
@Table(
        name = "review_logs",
        indexes = {
                @Index(name = "idx_review_logs_user_reviewed_at", columnList = "user_id, reviewed_at")
        }
)
public class ReviewLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_id", nullable = false)
    private Problem problem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private int quality;

    @Column(name = "interval_days_after", nullable = false)
    private int intervalDaysAfter;

    @Column(name = "ease_factor_after", nullable = false)
    private double easeFactorAfter;

    @Column(name = "reviewed_at", nullable = false)
    private Instant reviewedAt;

    protected ReviewLog() {
        // Required by JPA
    }

    public ReviewLog(
            Problem problem,
            User user,
            int quality,
            int intervalDaysAfter,
            double easeFactorAfter,
            Instant reviewedAt
    ) {
        this.problem = problem;
        this.user = user;
        this.quality = quality;
        this.intervalDaysAfter = intervalDaysAfter;
        this.easeFactorAfter = easeFactorAfter;
        this.reviewedAt = reviewedAt.truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public Problem getProblem() {
        return problem;
    }

    public User getUser() {
        return user;
    }

    public int getQuality() {
        return quality;
    }

    public int getIntervalDaysAfter() {
        return intervalDaysAfter;
    }

    public double getEaseFactorAfter() {
        return easeFactorAfter;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}
