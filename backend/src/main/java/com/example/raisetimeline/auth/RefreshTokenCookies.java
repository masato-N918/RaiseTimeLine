package com.example.raisetimeline.auth;

import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * リフレッシュトークンを入れる Cookie を作る。
 *
 * <p>HttpOnly で JavaScript から読めなくし（XSS 対策）、SameSite=Strict で他サイトからのリクエストに付かないようにする （CSRF 対策）。Path
 * を認証 API に絞り、ほかの API には送らない。
 */
@Component
public class RefreshTokenCookies {

  public static final String NAME = "refresh_token";
  static final String PATH = "/api/v1/auth";

  private final RefreshTokenProperties properties;

  public RefreshTokenCookies(RefreshTokenProperties properties) {
    this.properties = properties;
  }

  public ResponseCookie create(String rawToken) {
    return base(rawToken).maxAge(properties.expiresIn()).build();
  }

  public ResponseCookie clear() {
    return base("").maxAge(Duration.ZERO).build();
  }

  private ResponseCookie.ResponseCookieBuilder base(String value) {
    return ResponseCookie.from(NAME, value)
        .httpOnly(true)
        .secure(properties.cookieSecure())
        .sameSite("Strict")
        .path(PATH);
  }
}
