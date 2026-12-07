package com.example.raisetimeline.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** JWT の設定（app.jwt.*）。秘密鍵は環境変数 JWT_SECRET で渡す（NFR-08）。 */
@ConfigurationProperties("app.jwt")
public record JwtProperties(String secret, Duration expiresIn) {

  /** HS256 では 256 ビット（32 バイト）以上の鍵が必要。 */
  static final int MIN_SECRET_BYTES = 32;

  public JwtProperties {
    if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
      throw new IllegalArgumentException("app.jwt.secret（環境変数 JWT_SECRET）に 32 バイト以上の秘密鍵を設定してください");
    }
    if (expiresIn == null || expiresIn.isNegative() || expiresIn.isZero()) {
      throw new IllegalArgumentException("app.jwt.expires-in には正の期間を設定してください");
    }
  }
}
