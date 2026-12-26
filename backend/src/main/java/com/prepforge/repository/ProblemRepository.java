package com.prepforge.repository;

import com.prepforge.entity.Problem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

/**
 * Spring Data JPA repository for user-scoped {@link Problem} queries and dynamic filtering.
 */
public interface ProblemRepository extends JpaRepository<Problem, Long>, JpaSpecificationExecutor<Problem> {

    Optional<Problem> findByIdAndUserId(Long id, Long userId);

    Optional<Problem> findByUserIdAndLeetcodeNumber(Long userId, Integer leetcodeNumber);

    boolean existsByUserIdAndLeetcodeNumber(Long userId, Integer leetcodeNumber);

    boolean existsByUserIdAndLeetcodeNumberAndIdNot(Long userId, Integer leetcodeNumber, Long id);
}
