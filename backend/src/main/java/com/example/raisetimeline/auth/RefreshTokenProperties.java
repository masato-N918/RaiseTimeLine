package com.example.raisetimeline.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * リフレッシュトークンの設定（app.refresh-token.*）。
 *
 * @param expiresIn 有効期間
 * @param cookieSecure Cookie に Secure 属性を付けるか（本番は true。http で動かすローカルだけ false）
 */
@ConfigurationProperties("app.refresh-token")
public record RefreshTokenProperties(Duration expiresIn, boolean cookieSecure) {

  public RefreshTokenProperties {
    if (expiresIn == null || expiresIn.isNegative() || expiresIn.isZero()) {
      throw new IllegalArgumentException("app.refresh-token.expires-in には正の期間を設定してください");
    }
  }
}
