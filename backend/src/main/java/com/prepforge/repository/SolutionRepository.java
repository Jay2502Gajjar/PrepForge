package com.prepforge.repository;

import com.prepforge.entity.Solution;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for user-scoped {@link Solution} lookups.
 */
public interface SolutionRepository extends JpaRepository<Solution, Long> {

    List<Solution> findByProblemIdAndProblemUserIdOrderByCreatedAtAscIdAsc(Long problemId, Long userId);

    Optional<Solution> findByIdAndProblemIdAndProblemUserId(Long id, Long problemId, Long userId);

    Optional<Solution> findByProblemIdAndTitleIgnoreCaseAndLanguageIgnoreCase(
            Long problemId, String title, String language
    );
}
