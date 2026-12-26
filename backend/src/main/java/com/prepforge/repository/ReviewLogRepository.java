package com.prepforge.repository;

import com.prepforge.entity.ReviewLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA repository for immutable {@link ReviewLog} history records.
 */
public interface ReviewLogRepository extends JpaRepository<ReviewLog, Long> {

    List<ReviewLog> findByProblemIdAndUserIdOrderByReviewedAtDescIdDesc(Long problemId, Long userId);
}
