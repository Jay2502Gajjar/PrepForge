package com.prepforge.repository;

import com.prepforge.dto.CreatePatRequest;
import com.prepforge.dto.CreatePatResponse;
import com.prepforge.dto.CreateSolutionRequest;
import com.prepforge.dto.SyncProblemRequest;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.entity.RefreshToken;
import com.prepforge.entity.TokenScope;
import com.prepforge.entity.User;
import com.prepforge.exception.DuplicateResourceException;
import com.prepforge.exception.InvalidRefreshTokenException;
import com.prepforge.security.TokenHashing;
import com.prepforge.service.PatService;
import com.prepforge.service.RefreshTokenService;
import com.prepforge.service.SyncService;
import com.prepforge.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Transactional
class V4IntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PatService patService;

    @Autowired
    private SyncService syncService;

    private User createUser(String suffix) {
        return userRepository.saveAndFlush(
                new User("v4_" + suffix, "v4_" + suffix + "@example.com", "hashed")
        );
    }

    @Test
    void refreshTokenRotatesAndReuseRevokesEntireFamily() {
        User user = createUser("rt");
        String t1 = refreshTokenService.issueForLogin(user);

        RefreshTokenService.RotationResult rot1 = refreshTokenService.rotate(t1);
        String t2 = rot1.rawRefreshToken();
        assertThat(t2).isNotEqualTo(t1);

        // Reuse of revoked t1 must throw AND revoke t2 (same family_id)
        assertThatThrownBy(() -> refreshTokenService.rotate(t1))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessageContaining("reuse detected");

        RefreshToken storedT2 = refreshTokenRepository.findByTokenHash(TokenHashing.sha256Hex(t2)).orElseThrow();
        assertThat(storedT2.isRevoked()).isTrue();
    }

    @Test
    void patAuthenticatesUpdatesLastUsedAndSoftRevokes() {
        User user = createUser("pat");
        CreatePatResponse created = patService.createToken(
                user.getEmail(),
                new CreatePatRequest("Ext", List.of(TokenScope.PROBLEMS_WRITE), 30)
        );

        assertThat(created.token()).startsWith("pf_pat_");
        assertThat(patService.authenticateAndTouch(created.token())).isPresent();
        assertThat(patService.listTokens(user.getEmail()).getFirst().lastUsedAt()).isNotNull();

        patService.revokeToken(user.getEmail(), created.pat().id());
        assertThat(patService.authenticateAndTouch(created.token())).isEmpty();
    }

    @Test
    void syncProblemIsIdempotentReplaysAndRejectsPayloadMismatch() {
        User user = createUser("sync");
        SyncProblemRequest req = new SyncProblemRequest(
                1, "Two Sum", "https://leetcode.com/problems/two-sum/",
                Difficulty.EASY, ProblemStatus.SOLVED, List.of("Array", "Hash Table"),
                "Map approach",
                new CreateSolutionRequest("Hash Map", "Java", "return map;", "One pass", "O(n)", "O(n)")
        );

        SyncService.SyncOutcome first = syncService.syncProblem(user.getEmail(), "ext-key-1", req);
        assertThat(first.status()).isEqualTo(201);
        assertThat(first.replayed()).isFalse();

        SyncService.SyncOutcome replay = syncService.syncProblem(user.getEmail(), "ext-key-1", req);
        assertThat(replay.status()).isEqualTo(201);
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.bodyJson()).isEqualTo(first.bodyJson());

        SyncProblemRequest changed = new SyncProblemRequest(
                1, "Two Sum Modified", null, Difficulty.EASY, ProblemStatus.SOLVED, List.of(), null, null
        );
        assertThatThrownBy(() -> syncService.syncProblem(user.getEmail(), "ext-key-1", changed))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("different payload");

        // New key upserts existing problem & solution (returns 200 OK)
        SyncService.SyncOutcome upsert = syncService.syncProblem(user.getEmail(), "ext-key-2", req);
        assertThat(upsert.status()).isEqualTo(200);
        assertThat(upsert.bodyJson()).contains("\"problemAction\":\"UPDATED\"");
        assertThat(upsert.bodyJson()).contains("\"solutionAction\":\"UPDATED\"");
    }
}
