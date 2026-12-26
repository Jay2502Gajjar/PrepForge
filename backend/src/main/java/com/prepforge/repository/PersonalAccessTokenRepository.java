package com.prepforge.repository;

import com.prepforge.entity.PersonalAccessToken;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for user-scoped {@link PersonalAccessToken} records.
 */
public interface PersonalAccessTokenRepository extends JpaRepository<PersonalAccessToken, Long> {

    @EntityGraph(attributePaths = {"user"})
    Optional<PersonalAccessToken> findByTokenHash(String tokenHash);

    List<PersonalAccessToken> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    Optional<PersonalAccessToken> findByIdAndUserId(Long id, Long userId);
}
