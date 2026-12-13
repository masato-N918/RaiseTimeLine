package com.example.raisetimeline.auth;

import com.example.raisetimeline.auth.dto.AuthResponse;
import com.example.raisetimeline.auth.dto.AuthResult;
import com.example.raisetimeline.auth.dto.LoginRequest;
import com.example.raisetimeline.auth.dto.RegisterRequest;
import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse;
import com.example.raisetimeline.user.dto.UserSummary;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 認証 API（docs/05_api.md A01〜A05）。リフレッシュトークンは本文ではなく HttpOnly Cookie で渡す。 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthService authService;
  private final RefreshTokenCookies cookies;

  public AuthController(AuthService authService, RefreshTokenCookies cookies) {
    this.authService = authService;
    this.cookies = cookies;
  }

  /** A01: ユーザ登録（F01）。 */
  @PostMapping("/register")
  public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
    return withRefreshCookie(HttpStatus.CREATED, authService.register(request));
  }

  /** A02: ログイン（F02）。 */
  @PostMapping("/login")
  public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
    return withRefreshCookie(HttpStatus.OK, authService.login(request));
  }

  /** A03: ログイン中のユーザ（F02）。 */
  @GetMapping("/me")
  public UserSummary me(@AuthenticationPrincipal Jwt jwt) {
    return authService.me(Long.parseLong(jwt.getSubject()));
  }

  /** A04: アクセストークンの再発行（F02）。失敗したら Cookie も消して、フロントをログイン画面に戻す。 */
  @PostMapping("/refresh")
  public ResponseEntity<?> refresh(
      @CookieValue(name = RefreshTokenCookies.NAME, required = false) String refreshToken) {
    try {
      return withRefreshCookie(HttpStatus.OK, authService.refresh(refreshToken));
    } catch (ApiException ex) {
      if (ex.errorCode() != ErrorCode.UNAUTHORIZED) {
        throw ex;
      }
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
          .body(ErrorResponse.of(ErrorCode.UNAUTHORIZED));
    }
  }

  /** A05: ログアウト（F02）。何度呼んでも 204。 */
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(
      @CookieValue(name = RefreshTokenCookies.NAME, required = false) String refreshToken) {
    authService.logout(refreshToken);
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
        .build();
  }

  private ResponseEntity<AuthResponse> withRefreshCookie(HttpStatus status, AuthResult result) {
    return ResponseEntity.status(status)
        .header(HttpHeaders.SET_COOKIE, cookies.create(result.refreshToken()).toString())
        .body(result.body());
  }
}
