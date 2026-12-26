package com.prepforge.repository;

import com.prepforge.entity.Difficulty;
import com.prepforge.entity.Problem;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ProblemRepositoryTest {

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private UserRepository userRepository;

    private User createUser(String suffix) {
        return userRepository.saveAndFlush(
                new User("prob_repo_" + suffix, "prob_repo_" + suffix + "@example.com", "hashed-secret")
        );
    }

    @Test
    void saveProblemPersistsTopicsAndTimestamps() {
        User user = createUser("save");
        Problem saved = problemRepository.saveAndFlush(new Problem(
                user,
                1,
                "Two Sum",
                "https://leetcode.com/problems/two-sum/",
                Difficulty.EASY,
                ProblemStatus.SOLVED,
                Set.of("Array", "Hash Table"),
                "Use a hash map"
        ));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getTopics()).containsExactlyInAnyOrder("Array", "Hash Table");
        assertThat(saved.getSolvedAt()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(problemRepository.findByIdAndUserId(saved.getId(), user.getId())).isPresent();
    }

    @Test
    void uniqueConstraintRejectsDuplicateLeetcodeNumberForSameUser() {
        User user = createUser("dup");
        problemRepository.saveAndFlush(new Problem(
                user, 1, "Two Sum", null, Difficulty.EASY, ProblemStatus.UNSOLVED, Set.of(), null
        ));

        assertThatThrownBy(() -> problemRepository.saveAndFlush(new Problem(
                user, 1, "Two Sum Copy", null, Difficulty.EASY, ProblemStatus.UNSOLVED, Set.of(), null
        ))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void allowsMultipleNullLeetcodeNumbersForSameUser() {
        User user = createUser("nulls");
        Problem first = problemRepository.saveAndFlush(new Problem(
                user, null, "Custom One", null, Difficulty.MEDIUM, ProblemStatus.UNSOLVED, Set.of(), null
        ));
        Problem second = problemRepository.saveAndFlush(new Problem(
                user, null, "Custom Two", null, Difficulty.HARD, ProblemStatus.UNSOLVED, Set.of(), null
        ));

        assertThat(first.getId()).isNotNull();
        assertThat(second.getId()).isNotNull();
        assertThat(first.getId()).isNotEqualTo(second.getId());
    }

    @Test
    void allowsSameLeetcodeNumberForDifferentUsers() {
        User userA = createUser("a");
        User userB = createUser("b");

        Problem problemA = problemRepository.saveAndFlush(new Problem(
                userA, 1, "Two Sum", null, Difficulty.EASY, ProblemStatus.UNSOLVED, Set.of(), null
        ));
        Problem problemB = problemRepository.saveAndFlush(new Problem(
                userB, 1, "Two Sum", null, Difficulty.EASY, ProblemStatus.SOLVED, Set.of(), null
        ));

        assertThat(problemRepository.findByIdAndUserId(problemA.getId(), userB.getId())).isEmpty();
        assertThat(problemRepository.findByIdAndUserId(problemB.getId(), userA.getId())).isEmpty();
    }

    @Test
    void filtersByUserStatusDifficultyTopicAndSearch() {
        User userA = createUser("filter_a");
        User userB = createUser("filter_b");

        problemRepository.saveAndFlush(new Problem(
                userA, 1, "Two Sum", null, Difficulty.EASY, ProblemStatus.UNSOLVED, Set.of("Array", "Hash Table"), null
        ));
        problemRepository.saveAndFlush(new Problem(
                userA, 146, "LRU Cache", null, Difficulty.MEDIUM, ProblemStatus.SOLVED, Set.of("Hash Table", "Linked List"), null
        ));
        problemRepository.saveAndFlush(new Problem(
                userB, 1, "Two Sum Other", null, Difficulty.EASY, ProblemStatus.UNSOLVED, Set.of("Array"), null
        ));

        PageRequest page = PageRequest.of(0, 10);

        Page<Problem> allA = problemRepository.findAll(
                ProblemSpecifications.forUserWithFilters(userA.getId(), null, null, null, null), page);
        assertThat(allA.getTotalElements()).isEqualTo(2);

        Page<Problem> easyA = problemRepository.findAll(
                ProblemSpecifications.forUserWithFilters(userA.getId(), null, Difficulty.EASY, null, null), page);
        assertThat(easyA.getContent()).extracting(Problem::getTitle).containsExactly("Two Sum");

        Page<Problem> solvedA = problemRepository.findAll(
                ProblemSpecifications.forUserWithFilters(userA.getId(), ProblemStatus.SOLVED, null, null, null), page);
        assertThat(solvedA.getContent()).extracting(Problem::getTitle).containsExactly("LRU Cache");

        Page<Problem> topicA = problemRepository.findAll(
                ProblemSpecifications.forUserWithFilters(userA.getId(), null, null, "hash table", null), page);
        assertThat(topicA.getTotalElements()).isEqualTo(2);

        Page<Problem> searchTitle = problemRepository.findAll(
                ProblemSpecifications.forUserWithFilters(userA.getId(), null, null, null, "lru"), page);
        assertThat(searchTitle.getContent()).extracting(Problem::getTitle).containsExactly("LRU Cache");

        Page<Problem> searchNumber = problemRepository.findAll(
                ProblemSpecifications.forUserWithFilters(userA.getId(), null, null, null, "146"), page);
        assertThat(searchNumber.getContent()).extracting(Problem::getTitle).containsExactly("LRU Cache");
    }
}
