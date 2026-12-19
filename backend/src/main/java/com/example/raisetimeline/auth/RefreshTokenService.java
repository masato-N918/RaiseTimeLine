package com.example.raisetimeline.auth;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.user.User;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * リフレッシュトークンの発行・ローテーション・失効（F02 5章）。
 *
 * <p>トークンは推測できない乱数（256 ビット）なので、DB には BCrypt ではなく SHA-256 のハッシュを保存すれば十分。
 */
@Service
public class RefreshTokenService {

  private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
  private static final int TOKEN_BYTES = 32;

  private final RefreshTokenRepository repository;
  private final RefreshTokenProperties properties;
  private final Clock clock;
  private final SecureRandom secureRandom = new SecureRandom();

  public RefreshTokenService(
      RefreshTokenRepository repository, RefreshTokenProperties properties, Clock clock) {
    this.repository = repository;
    this.properties = properties;
    this.clock = clock;
  }

  /** ローテーションで発行し直した結果。 */
  public record Rotated(User user, String rawToken) {}

  /** ログイン・登録時に、新しい family のトークンを発行する。戻り値は Cookie に入れる生のトークン。 */
  @Transactional
  public String issue(User user) {
    return issue(user, UUID.randomUUID());
  }

  /**
   * トークンを検証して失効させ、同じ family で新しいトークンを発行する。
   *
   * <p>失効済みのトークンが送られてきたら、盗まれて使い回されたとみなし、同じ family を全部失効する。
   *
   * @throws ApiException UNAUTHORIZED（トークンなし・不明・期限切れ・失効済み）
   */
  @Transactional(noRollbackFor = ApiException.class)
  public Rotated rotate(String rawToken) {
    RefreshToken current = findForUpdate(rawToken);
    Instant now = clock.instant();
    if (current.isRevoked()) {
      log.atWarn()
          .addKeyValue("event", "auth.refresh.reuse")
          .addKeyValue("userId", String.valueOf(current.getUser().getId()))
          .log("失効済みのリフレッシュトークンが使われたため、同じ family を全部失効します");
      repository.revokeFamily(current.getFamilyId(), now);
      throw unauthorized();
    }
    if (current.isExpired(now)) {
      throw unauthorized();
    }
    current.revoke(now);
    User user = current.getUser();
    return new Rotated(user, issue(user, current.getFamilyId()));
  }

  /** ログアウト時に失効する。不明・失効済みのトークンは何もしない（ログアウトは冪等）。 */
  @Transactional
  public void revoke(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      return;
    }
    repository
        .findByTokenHashForUpdate(hash(rawToken))
        .ifPresent(token -> token.revoke(clock.instant()));
  }

  private String issue(User user, UUID familyId) {
    byte[] bytes = new byte[TOKEN_BYTES];
    secureRandom.nextBytes(bytes);
    String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant expiresAt = clock.instant().plus(properties.expiresIn());
    repository.save(new RefreshToken(user, hash(rawToken), familyId, expiresAt));
    return rawToken;
  }

  private RefreshToken findForUpdate(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      throw unauthorized();
    }
    return repository.findByTokenHashForUpdate(hash(rawToken)).orElseThrow(this::unauthorized);
  }

  private ApiException unauthorized() {
    return new ApiException(ErrorCode.UNAUTHORIZED);
  }

  static String hash(String rawToken) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
