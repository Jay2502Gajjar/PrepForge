package com.prepforge.repository;

import com.prepforge.entity.SyncIdempotencyKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link SyncIdempotencyKey} records.
 */
public interface SyncIdempotencyKeyRepository extends JpaRepository<SyncIdempotencyKey, Long> {

    Optional<SyncIdempotencyKey> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);
}
