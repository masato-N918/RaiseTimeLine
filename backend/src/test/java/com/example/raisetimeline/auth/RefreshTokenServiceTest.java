package com.example.raisetimeline.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.user.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * リフレッシュトークンの発行・ローテーション・失効（F02 5章）。
 *
 * <p>使い回しの検知と失効の流れは AuthControllerTest で通しで確かめている。ここでは時刻（期限切れの境界）とリポジトリへの呼び方を確かめる。
 */
@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

  static final Instant NOW = Instant.parse("2026-12-19T00:00:00Z");
  static final Duration EXPIRES_IN = Duration.ofDays(14);

  @Mock RefreshTokenRepository repository;

  final User user = new User("taro", "たろう", "taro@example.com", "hash");

  RefreshTokenService service;

  @BeforeEach
  void setUp() {
    service =
        new RefreshTokenService(
            repository,
            new RefreshTokenProperties(EXPIRES_IN, false),
            Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void issueStoresOnlySha256HashWithExpiry() {
    String raw = service.issue(user);

    ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
    verify(repository).save(captor.capture());
    RefreshToken saved = captor.getValue();
    // 32 バイトの乱数を Base64URL（パディングなし）にしたもの
    assertThat(raw).hasSize(43).doesNotContain("=", "+", "/");
    assertThat(saved.getTokenHash()).isEqualTo(RefreshTokenService.hash(raw)).hasSize(64);
    assertThat(saved.getTokenHash()).isNotEqualTo(raw);
    assertThat(saved.getExpiresAt()).isEqualTo(NOW.plus(EXPIRES_IN));
    assertThat(saved.getUser()).isSameAs(user);
  }

  @Test
  void issueStartsNewFamilyEachLogin() {
    service.issue(user);
    service.issue(user);

    ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
    verify(repository, times(2)).save(captor.capture());
    assertThat(captor.getAllValues().get(0).getFamilyId())
        .isNotEqualTo(captor.getAllValues().get(1).getFamilyId());
  }

  @Test
  void rotateRevokesCurrentAndIssuesInSameFamily() {
    UUID family = UUID.randomUUID();
    RefreshToken current = stored("old", family, NOW.plusSeconds(1));

    RefreshTokenService.Rotated rotated = service.rotate("old");

    assertThat(current.getRevokedAt()).isEqualTo(NOW);
    assertThat(rotated.user()).isSameAs(user);
    assertThat(rotated.rawToken()).isNotEqualTo("old");
    ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
    verify(repository).save(captor.capture());
    assertThat(captor.getValue().getFamilyId()).isEqualTo(family);
    assertThat(captor.getValue().getTokenHash())
        .isEqualTo(RefreshTokenService.hash(rotated.rawToken()));
  }

  /** 期限ちょうどは期限切れ。期限切れは使い回しではないので、family は失効しない。 */
  @Test
  void rotateRejectsTokenAtExpiryWithoutRevokingFamily() {
    RefreshToken current = stored("old", UUID.randomUUID(), NOW);

    assertUnauthorized(() -> service.rotate("old"));

    assertThat(current.isRevoked()).isFalse();
    verify(repository, never()).revokeFamily(any(), any());
    verify(repository, never()).save(any());
  }

  /** 失効済みのトークンが送られたら盗まれたとみなし、同じ family をすべて失効する。 */
  @Test
  void rotateWithRevokedTokenRevokesWholeFamily() {
    UUID family = UUID.randomUUID();
    RefreshToken current = stored("old", family, NOW.plusSeconds(60));
    current.revoke(NOW.minusSeconds(10));

    assertUnauthorized(() -> service.rotate("old"));

    verify(repository).revokeFamily(family, NOW);
    verify(repository, never()).save(any());
  }

  @Test
  void rotateRejectsUnknownToken() {
    when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.empty());

    assertUnauthorized(() -> service.rotate("unknown"));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "  "})
  void rotateRejectsMissingTokenWithoutQuery(String raw) {
    assertUnauthorized(() -> service.rotate(raw));

    verifyNoInteractions(repository);
  }

  @Test
  void revokeIsIdempotent() {
    RefreshToken current = stored("old", UUID.randomUUID(), NOW.plusSeconds(60));
    current.revoke(NOW.minusSeconds(10));

    service.revoke("old");

    // 先に失効した日時のまま変えない
    assertThat(current.getRevokedAt()).isEqualTo(NOW.minusSeconds(10));
  }

  @Test
  void revokeIgnoresUnknownToken() {
    when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.empty());

    service.revoke("unknown");
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "  "})
  void revokeWithoutTokenDoesNothing(String raw) {
    service.revoke(raw);

    verifyNoInteractions(repository);
  }

  private RefreshToken stored(String raw, UUID family, Instant expiresAt) {
    RefreshToken token = new RefreshToken(user, RefreshTokenService.hash(raw), family, expiresAt);
    when(repository.findByTokenHashForUpdate(RefreshTokenService.hash(raw)))
        .thenReturn(Optional.of(token));
    return token;
  }

  private static void assertUnauthorized(Runnable action) {
    assertThatThrownBy(action::run)
        .isInstanceOfSatisfying(
            ApiException.class, ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
  }
}
