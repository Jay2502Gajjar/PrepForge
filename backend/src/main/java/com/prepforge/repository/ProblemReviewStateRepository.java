package com.prepforge.repository;

import com.prepforge.entity.ProblemReviewState;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

/**
 * Spring Data JPA repository for user-scoped SM-2 {@link ProblemReviewState} records.
 */
public interface ProblemReviewStateRepository extends JpaRepository<ProblemReviewState, Long> {

    Optional<ProblemReviewState> findByProblemIdAndUserId(Long problemId, Long userId);

    @EntityGraph(attributePaths = {"problem"})
    Page<ProblemReviewState> findByUserIdAndNextReviewAtLessThanEqual(
            Long userId,
            Instant now,
            Pageable pageable
    );
}
