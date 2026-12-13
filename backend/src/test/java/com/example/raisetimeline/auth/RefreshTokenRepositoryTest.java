package com.example.raisetimeline.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.example.raisetimeline.user.User;
import com.example.raisetimeline.user.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

/** refresh_tokens テーブルの制約と、family 単位の失効を実際の PostgreSQL で確かめる。 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class RefreshTokenRepositoryTest {

  @Autowired RefreshTokenRepository repository;
  @Autowired UserRepository userRepository;
  @Autowired TestEntityManager entityManager;

  User user;
  final Instant expiresAt = Instant.now().plus(14, ChronoUnit.DAYS);

  @BeforeEach
  void setUp() {
    user = userRepository.saveAndFlush(new User("taro_dev", "たろう", "taro@example.com", "h"));
  }

  @Test
  void findsByHash() {
    repository.saveAndFlush(new RefreshToken(user, "a".repeat(64), UUID.randomUUID(), expiresAt));

    assertThat(repository.findByTokenHashForUpdate("a".repeat(64)))
        .hasValueSatisfying(t -> assertThat(t.getUser().getUsername()).isEqualTo("taro_dev"));
    assertThat(repository.findByTokenHashForUpdate("b".repeat(64))).isEmpty();
  }

  @Test
  void rejectsDuplicateHash() {
    repository.saveAndFlush(new RefreshToken(user, "a".repeat(64), UUID.randomUUID(), expiresAt));

    assertThatThrownBy(() ->
            repository.saveAndFlush(
                new RefreshToken(user, "a".repeat(64), UUID.randomUUID(), expiresAt)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void revokeFamilyRevokesOnlyThatFamily() {
    UUID family = UUID.randomUUID();
    UUID otherFamily = UUID.randomUUID();
    repository.save(new RefreshToken(user, "a".repeat(64), family, expiresAt));
    repository.save(new RefreshToken(user, "b".repeat(64), family, expiresAt));
    repository.saveAndFlush(new RefreshToken(user, "c".repeat(64), otherFamily, expiresAt));

    int count = repository.revokeFamily(family, Instant.now());

    assertThat(count).isEqualTo(2);
    assertThat(repository.findByTokenHashForUpdate("a".repeat(64)).orElseThrow().isRevoked())
        .isTrue();
    assertThat(repository.findByTokenHashForUpdate("b".repeat(64)).orElseThrow().isRevoked())
        .isTrue();
    assertThat(repository.findByTokenHashForUpdate("c".repeat(64)).orElseThrow().isRevoked())
        .isFalse();
  }

  @Test
  void deletingUserDeletesTokens() {
    repository.saveAndFlush(new RefreshToken(user, "a".repeat(64), UUID.randomUUID(), expiresAt));

    // DB 側の ON DELETE CASCADE を確かめるため、JPA が持っているトークンを手放してから消す
    entityManager.clear();
    userRepository.deleteById(user.getId());
    userRepository.flush();

    assertThat(repository.count()).isZero();
  }
}
