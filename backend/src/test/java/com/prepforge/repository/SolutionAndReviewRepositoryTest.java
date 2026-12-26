package com.prepforge.repository;

import com.prepforge.dto.AnalyticsOverviewResponse;
import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ProblemSearchResultResponse;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.Problem;
import com.prepforge.entity.ProblemReviewState;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.entity.ReviewLog;
import com.prepforge.entity.Solution;
import com.prepforge.entity.User;
import com.prepforge.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Transactional
class SolutionAndReviewRepositoryTest extends PostgresIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private SolutionRepository solutionRepository;

    @Autowired
    private ProblemReviewStateRepository reviewStateRepository;

    @Autowired
    private ReviewLogRepository reviewLogRepository;

    @Autowired
    private ProblemSearchRepository problemSearchRepository;

    @Autowired
    private AnalyticsRepository analyticsRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User createUser(String suffix) {
        return userRepository.saveAndFlush(
                new User("v2_repo_" + suffix, "v2_repo_" + suffix + "@example.com", "hashed")
        );
    }

    private Problem createProblem(User user, Integer number, String title, Difficulty diff, ProblemStatus status, Set<String> topics) {
        return problemRepository.saveAndFlush(
                new Problem(user, number, title, null, diff, status, topics, "Notes for " + title)
        );
    }

    @Test
    void mapsIdSharesPrimaryKeyWithProblem() {
        User user = createUser("mapsid");
        Problem problem = createProblem(user, 1, "Two Sum", Difficulty.EASY, ProblemStatus.SOLVED, Set.of("Array"));
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        ProblemReviewState saved = reviewStateRepository.saveAndFlush(new ProblemReviewState(problem, user, now));
        assertThat(saved.getProblemId()).isEqualTo(problem.getId());
    }

    @Test
    void onDeleteCascadeRemovesSolutionsReviewStateAndLogs() {
        User user = createUser("cascade");
        // Empty topics: V1's fk_problem_topics_problem lacks ON DELETE CASCADE on raw SQL deletes (to be hardened in V5)
        Problem problem = createProblem(user, 1, "Two Sum", Difficulty.EASY, ProblemStatus.SOLVED, Set.of());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        solutionRepository.saveAndFlush(new Solution(problem, "Hash Map", "Java", "return map;", "Fast", "O(n)", "O(n)"));
        reviewStateRepository.saveAndFlush(new ProblemReviewState(problem, user, now));
        reviewLogRepository.saveAndFlush(new ReviewLog(problem, user, 5, 1, 2.6, now));

        jdbcTemplate.update("DELETE FROM problems WHERE id = ?", problem.getId());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM solutions WHERE problem_id = ?", Integer.class, problem.getId()
        )).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM problem_review_states WHERE problem_id = ?", Integer.class, problem.getId()
        )).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM review_logs WHERE problem_id = ?", Integer.class, problem.getId()
        )).isZero();
    }

    @Test
    void dueQueueOrdersByNextReviewAtAscAndScopesByUser() {
        User alice = createUser("due_a");
        User bob = createUser("due_b");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        Problem pLate = createProblem(alice, 1, "Later", Difficulty.EASY, ProblemStatus.REVISION, Set.of());
        Problem pEarly = createProblem(alice, 2, "Earlier", Difficulty.MEDIUM, ProblemStatus.REVISION, Set.of());
        Problem pFuture = createProblem(alice, 3, "Future", Difficulty.HARD, ProblemStatus.SOLVED, Set.of());
        Problem pBob = createProblem(bob, 1, "Bob Problem", Difficulty.EASY, ProblemStatus.REVISION, Set.of());

        reviewStateRepository.saveAndFlush(new ProblemReviewState(pLate, alice, now.minus(1, ChronoUnit.HOURS)));
        reviewStateRepository.saveAndFlush(new ProblemReviewState(pEarly, alice, now.minus(5, ChronoUnit.HOURS)));
        reviewStateRepository.saveAndFlush(new ProblemReviewState(pFuture, alice, now.plus(3, ChronoUnit.DAYS)));
        reviewStateRepository.saveAndFlush(new ProblemReviewState(pBob, bob, now.minus(2, ChronoUnit.HOURS)));

        Page<ProblemReviewState> page = reviewStateRepository.findByUserIdAndNextReviewAtLessThanEqual(
                alice.getId(), now, PageRequest.of(0, 10, Sort.by(Sort.Order.asc("nextReviewAt")))
        );

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent())
                .extracting(s -> s.getProblem().getTitle())
                .containsExactly("Earlier", "Later");
    }

    @Test
    void reviewLogsQualityCheckConstraintRejectsOutOfRangeValues() {
        User user = createUser("chk");
        Problem problem = createProblem(user, 1, "Two Sum", Difficulty.EASY, ProblemStatus.SOLVED, Set.of());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        assertThatThrownBy(() -> reviewLogRepository.saveAndFlush(
                new ReviewLog(problem, user, 6, 1, 2.5, now)
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void fullTextSearchMatchesTitleTopicsSolutionsAndRespectsUserScope() {
        User alice = createUser("fts_a");
        User bob = createUser("fts_b");

        Problem pTitle = createProblem(alice, 198, "House Robber Dynamic Programming", Difficulty.MEDIUM, ProblemStatus.SOLVED, Set.of("DP"));
        Problem pSol = createProblem(alice, 322, "Coin Change", Difficulty.MEDIUM, ProblemStatus.UNSOLVED, Set.of("Dynamic Programming"));
        solutionRepository.saveAndFlush(new Solution(
                pSol, "Bottom Up", "Python", "dp = [0]", "Classic knapsack recurrence", "O(n*amount)", "O(amount)"
        ));
        createProblem(bob, 198, "Bob House Robber", Difficulty.MEDIUM, ProblemStatus.SOLVED, Set.of("Dynamic Programming"));

        PagedResponse<ProblemSearchResultResponse> byTitle = problemSearchRepository.search(alice.getId(), "dynamic", 0, 20);
        assertThat(byTitle.totalElements()).isEqualTo(2);
        assertThat(byTitle.items().getFirst().id()).isEqualTo(pTitle.getId()); // Weight A title beats Weight B topic

        PagedResponse<ProblemSearchResultResponse> bySolution = problemSearchRepository.search(alice.getId(), "knapsack", 0, 20);
        assertThat(bySolution.totalElements()).isEqualTo(1);
        assertThat(bySolution.items().getFirst().id()).isEqualTo(pSol.getId());
        assertThat(bySolution.items().getFirst().topics()).containsExactly("Dynamic Programming");

        // User B must never see User A's search hits
        PagedResponse<ProblemSearchResultResponse> bobSearch = problemSearchRepository.search(bob.getId(), "knapsack", 0, 20);
        assertThat(bobSearch.totalElements()).isZero();
    }

    @Test
    void searchVectorUpdatesOnProblemTopicAndSolutionMutations() {
        User alice = createUser("fts_mut");
        Problem problem = createProblem(alice, 42, "Trapping Rain Water", Difficulty.HARD, ProblemStatus.UNSOLVED, Set.of("Two Pointers"));
        Solution solution = solutionRepository.saveAndFlush(new Solution(
                problem, "Monotonic Stack", "Java", "Deque<Integer> stack;", "Track bounding walls", "O(n)", "O(n)"
        ));

        assertThat(problemSearchRepository.search(alice.getId(), "monotonic", 0, 20).totalElements()).isEqualTo(1);
        assertThat(problemSearchRepository.search(alice.getId(), "pointers", 0, 20).totalElements()).isEqualTo(1);

        // Update problem notes
        problem.setNotes("Prefix suffix maximum heights");
        problemRepository.saveAndFlush(problem);
        assertThat(problemSearchRepository.search(alice.getId(), "prefix", 0, 20).totalElements()).isEqualTo(1);

        // Update solution explanation
        solution.setTitle("Optimal Constant Space");
        solution.setExplanation("Left and right pointers");
        solutionRepository.saveAndFlush(solution);
        assertThat(problemSearchRepository.search(alice.getId(), "monotonic", 0, 20).totalElements()).isZero();
        assertThat(problemSearchRepository.search(alice.getId(), "optimal", 0, 20).totalElements()).isEqualTo(1);

        // Replace topics (removes old topic via AFTER DELETE trigger)
        problem.replaceTopics(Set.of("Stack"));
        problemRepository.saveAndFlush(problem);
        assertThat(problemSearchRepository.search(alice.getId(), "stack", 0, 20).totalElements()).isEqualTo(1);

        // Delete solution (removes solution terms via AFTER DELETE trigger)
        solutionRepository.delete(solution);
        solutionRepository.flush();
        assertThat(problemSearchRepository.search(alice.getId(), "optimal", 0, 20).totalElements()).isZero();
    }

    @Test
    void analyticsOverviewComputesStreakRetentionAndWeakestTopics() {
        User alice = createUser("analytics");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        Problem pGraph = createProblem(alice, 200, "Number of Islands", Difficulty.MEDIUM, ProblemStatus.REVISION, Set.of("Graph"));
        Problem pArray = createProblem(alice, 1, "Two Sum", Difficulty.EASY, ProblemStatus.SOLVED, Set.of("Array"));

        reviewStateRepository.saveAndFlush(new ProblemReviewState(pGraph, alice, now.minus(1, ChronoUnit.HOURS)));
        reviewLogRepository.saveAndFlush(new ReviewLog(pGraph, alice, 1, 1, 1.96, now));
        reviewLogRepository.saveAndFlush(new ReviewLog(pArray, alice, 5, 1, 2.6, now.minus(1, ChronoUnit.DAYS)));
        reviewLogRepository.saveAndFlush(new ReviewLog(pArray, alice, 4, 6, 2.6, now.minus(2, ChronoUnit.DAYS)));

        AnalyticsOverviewResponse overview = analyticsRepository.fetchOverview(alice.getId());
        assertThat(overview.totalProblems()).isEqualTo(2);
        assertThat(overview.solvedCount()).isEqualTo(1);
        assertThat(overview.revisionCount()).isEqualTo(1);
        assertThat(overview.unsolvedCount()).isZero();
        assertThat(overview.dueReviewCount()).isEqualTo(1);
        assertThat(overview.currentStreakDays()).isEqualTo(3);
        assertThat(overview.reviewsLast30Days()).isEqualTo(3);
        assertThat(overview.retentionRate30Days()).isEqualTo(66.67);
        assertThat(overview.weakestTopics()).isNotEmpty();
        assertThat(overview.weakestTopics().getFirst().topic()).isEqualTo("Graph");
    }

    @Test
    void analyticsOverviewReturnsZerosAndNullRetentionForEmptyUser() {
        User emptyUser = createUser("analytics_empty");

        AnalyticsOverviewResponse overview = analyticsRepository.fetchOverview(emptyUser.getId());
        assertThat(overview.totalProblems()).isZero();
        assertThat(overview.solvedCount()).isZero();
        assertThat(overview.revisionCount()).isZero();
        assertThat(overview.unsolvedCount()).isZero();
        assertThat(overview.dueReviewCount()).isZero();
        assertThat(overview.currentStreakDays()).isZero();
        assertThat(overview.reviewsLast30Days()).isZero();
        assertThat(overview.retentionRate30Days()).isNull();
        assertThat(overview.weakestTopics()).isEmpty();
    }

    @Test
    void analyticsStreakHandlesGapsAndYesterdayAnchor() {
        User bob = createUser("analytics_gap");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Problem problem = createProblem(bob, 70, "Climbing Stairs", Difficulty.EASY, ProblemStatus.SOLVED, Set.of("DP"));

        // Yesterday + 2 days ago, then gap on day -3, then review on day -4 -> streak must be 2
        reviewLogRepository.saveAndFlush(new ReviewLog(problem, bob, 4, 1, 2.5, now.minus(1, ChronoUnit.DAYS)));
        reviewLogRepository.saveAndFlush(new ReviewLog(problem, bob, 5, 6, 2.6, now.minus(2, ChronoUnit.DAYS)));
        reviewLogRepository.saveAndFlush(new ReviewLog(problem, bob, 3, 1, 2.36, now.minus(4, ChronoUnit.DAYS)));

        AnalyticsOverviewResponse overview = analyticsRepository.fetchOverview(bob.getId());
        assertThat(overview.currentStreakDays()).isEqualTo(2);
        assertThat(overview.reviewsLast30Days()).isEqualTo(3);
        assertThat(overview.retentionRate30Days()).isEqualTo(100.0);
    }
}
