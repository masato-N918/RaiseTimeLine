package com.example.raisetimeline.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.raisetimeline.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

/** users テーブルの制約を実際の PostgreSQL で確かめる。 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class UserRepositoryTest {

  @Autowired UserRepository userRepository;

  @Test
  void savesAndFindsByEmail() {
    User saved = userRepository.saveAndFlush(new User("taro_dev", "たろう", "taro@example.com", "h"));

    assertThat(saved.getId()).isNotNull();
    assertThat(saved.getCreatedAt()).isNotNull();
    assertThat(userRepository.findByEmail("taro@example.com")).isPresent();
    assertThat(userRepository.existsByUsername("taro_dev")).isTrue();
    assertThat(userRepository.existsByEmail("other@example.com")).isFalse();
  }

  @Test
  void rejectsDuplicateUsername() {
    userRepository.saveAndFlush(new User("taro_dev", "たろう", "a@example.com", "h"));

    assertThatThrownBy(
            () -> userRepository.saveAndFlush(new User("taro_dev", "別人", "b@example.com", "h")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void rejectsDuplicateEmail() {
    userRepository.saveAndFlush(new User("taro_dev", "たろう", "a@example.com", "h"));

    assertThatThrownBy(
            () -> userRepository.saveAndFlush(new User("hanako", "はなこ", "a@example.com", "h")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void rejectsUppercaseUsernameByCheckConstraint() {
    assertThatThrownBy(
            () -> userRepository.saveAndFlush(new User("Taro_Dev", "たろう", "a@example.com", "h")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
