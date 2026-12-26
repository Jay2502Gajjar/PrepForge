package com.prepforge.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * JPA entity representing a user-scoped LeetCode or custom coding problem.
 */
@Entity
@Table(
        name = "problems",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_problems_user_leetcode_number",
                        columnNames = {"user_id", "leetcode_number"}
                )
        },
        indexes = {
                @Index(name = "idx_problems_user_status", columnList = "user_id, status"),
                @Index(name = "idx_problems_user_difficulty", columnList = "user_id, difficulty")
        }
)
public class Problem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "leetcode_number")
    private Integer leetcodeNumber;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 500)
    private String url;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Difficulty difficulty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProblemStatus status = ProblemStatus.UNSOLVED;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "problem_topics", joinColumns = @JoinColumn(name = "problem_id"))
    @Column(name = "topic", nullable = false, length = 50)
    private Set<String> topics = new LinkedHashSet<>();

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "solved_at")
    private Instant solvedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Problem() {
        // Required by JPA
    }

    public Problem(
            User user,
            Integer leetcodeNumber,
            String title,
            String url,
            Difficulty difficulty,
            ProblemStatus status,
            Set<String> topics,
            String notes
    ) {
        this.user = user;
        this.leetcodeNumber = leetcodeNumber;
        this.title = title;
        this.url = url;
        this.difficulty = difficulty;
        this.topics = topics != null ? new LinkedHashSet<>(topics) : new LinkedHashSet<>();
        this.notes = notes;
        applyStatus(status != null ? status : ProblemStatus.UNSOLVED);
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Updates the problem status and maintains {@code solvedAt}:
     * sets it when entering {@code SOLVED} (if null), preserves it for {@code REVISION},
     * and clears it when returning to {@code UNSOLVED}.
     */
    public void applyStatus(ProblemStatus newStatus) {
        this.status = newStatus;
        if (newStatus == ProblemStatus.SOLVED) {
            if (this.solvedAt == null) {
                this.solvedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
            }
        } else if (newStatus == ProblemStatus.UNSOLVED) {
            this.solvedAt = null;
        }
    }

    public void replaceTopics(Set<String> newTopics) {
        this.topics.clear();
        if (newTopics != null) {
            this.topics.addAll(newTopics);
        }
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Integer getLeetcodeNumber() {
        return leetcodeNumber;
    }

    public void setLeetcodeNumber(Integer leetcodeNumber) {
        this.leetcodeNumber = leetcodeNumber;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(Difficulty difficulty) {
        this.difficulty = difficulty;
    }

    public ProblemStatus getStatus() {
        return status;
    }

    public Set<String> getTopics() {
        return topics;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Instant getSolvedAt() {
        return solvedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
