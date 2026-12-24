package com.prepforge.repository;

import com.prepforge.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void saveUserPopulatesIdAndTimestamps() {
        User saved = userRepository.saveAndFlush(
                new User("alice_test", "alice_test@example.com", "hashed-secret")
        );

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getUsername()).isEqualTo("alice_test");
        assertThat(saved.getEmail()).isEqualTo("alice_test@example.com");
        assertThat(saved.getPasswordHash()).isEqualTo("hashed-secret");
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }

    @Test
    void findAndExistsQueriesWorkForEmailAndUsername() {
        userRepository.saveAndFlush(
                new User("bob_test", "bob_test@example.com", "hashed-secret")
        );

        assertThat(userRepository.findByEmail("bob_test@example.com"))
                .isPresent()
                .get()
                .extracting(User::getUsername)
                .isEqualTo("bob_test");

        assertThat(userRepository.findByUsername("bob_test"))
                .isPresent()
                .get()
                .extracting(User::getEmail)
                .isEqualTo("bob_test@example.com");

        assertThat(userRepository.existsByEmail("bob_test@example.com")).isTrue();
        assertThat(userRepository.existsByUsername("bob_test")).isTrue();

        assertThat(userRepository.findByEmail("missing@example.com")).isEmpty();
        assertThat(userRepository.findByUsername("missing_user")).isEmpty();
        assertThat(userRepository.existsByEmail("missing@example.com")).isFalse();
        assertThat(userRepository.existsByUsername("missing_user")).isFalse();
    }

    @Test
    void duplicateEmailThrowsDataIntegrityViolation() {
        userRepository.saveAndFlush(
                new User("user_one", "shared@example.com", "hash-1")
        );

        assertThatThrownBy(() -> userRepository.saveAndFlush(
                new User("user_two", "shared@example.com", "hash-2")
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateUsernameThrowsDataIntegrityViolation() {
        userRepository.saveAndFlush(
                new User("shared_user", "one@example.com", "hash-1")
        );

        assertThatThrownBy(() -> userRepository.saveAndFlush(
                new User("shared_user", "two@example.com", "hash-2")
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void nullUsernameThrowsDataIntegrityViolation() {
        assertThatThrownBy(() -> userRepository.saveAndFlush(
                new User(null, "noname@example.com", "hash")
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void nullEmailThrowsDataIntegrityViolation() {
        assertThatThrownBy(() -> userRepository.saveAndFlush(
                new User("noemail", null, "hash")
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void nullPasswordHashThrowsDataIntegrityViolation() {
        assertThatThrownBy(() -> userRepository.saveAndFlush(
                new User("nopass", "nopass@example.com", null)
        )).isInstanceOf(DataIntegrityViolationException.class);
    }
}
