package com.example.raisetimeline.auth;

import com.example.raisetimeline.auth.dto.AuthResponse;
import com.example.raisetimeline.auth.dto.AuthResult;
import com.example.raisetimeline.auth.dto.LoginRequest;
import com.example.raisetimeline.auth.dto.RegisterRequest;
import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse;
import com.example.raisetimeline.config.openapi.ApiErrors;
import com.example.raisetimeline.config.openapi.OpenApiConfig;
import com.example.raisetimeline.user.dto.UserSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = OpenApiConfig.TAG_AUTH)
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
  @Operation(
      operationId = "register",
      summary = "A01: ユーザ登録",
      description = "登録後はそのままログイン状態になる（F01）。refresh_token Cookie も発行する。")
  @SecurityRequirements
  @ApiResponse(responseCode = "201", description = "登録したユーザとアクセストークン")
  @ApiErrors({ErrorCode.USERNAME_TAKEN, ErrorCode.EMAIL_TAKEN})
  @PostMapping("/register")
  public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
    return withRefreshCookie(HttpStatus.CREATED, authService.register(request));
  }

  /** A02: ログイン（F02）。 */
  @Operation(
      operationId = "login",
      summary = "A02: ログイン",
      description = "メールアドレスとパスワードでログインする（F02）。refresh_token Cookie も発行する。")
  @SecurityRequirements
  @ApiErrors(ErrorCode.INVALID_CREDENTIALS)
  @PostMapping("/login")
  public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
    return withRefreshCookie(HttpStatus.OK, authService.login(request));
  }

  /** A03: ログイン中のユーザ（F02）。 */
  @Operation(operationId = "getMe", summary = "A03: ログイン中のユーザ")
  @GetMapping("/me")
  public UserSummary me(@AuthenticationPrincipal Jwt jwt) {
    return authService.me(Long.parseLong(jwt.getSubject()));
  }

  /** A04: アクセストークンの再発行（F02）。失敗したら Cookie も消して、フロントをログイン画面に戻す。 */
  @Operation(
      operationId = "refreshToken",
      summary = "A04: アクセストークンの再発行",
      description =
          "refresh_token Cookie（HttpOnly、Path=/api/v1/auth）を使って再発行し、Cookie も新しくする（ローテーション）。失敗したら 401 にして Cookie を消す（F02）。")
  @SecurityRequirements
  @ApiResponse(
      responseCode = "200",
      description = "新しいアクセストークン",
      content = @Content(schema = @Schema(implementation = AuthResponse.class)))
  @ApiErrors(ErrorCode.UNAUTHORIZED)
  @PostMapping("/refresh")
  public ResponseEntity<?> refresh(
      @Parameter(description = "ログイン・登録・再発行のときに発行した HttpOnly Cookie（ブラウザが自動で送る）")
          @CookieValue(name = RefreshTokenCookies.NAME, required = false)
          String refreshToken) {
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
  @Operation(
      operationId = "logout",
      summary = "A05: ログアウト",
      description = "refresh_token Cookie のリフレッシュトークンを失効させ、Cookie を消す。何度呼んでも 204（F02）。")
  @SecurityRequirements
  @ApiResponse(responseCode = "204", description = "ログアウトした")
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(
      @Parameter(description = "ログイン・登録・再発行のときに発行した HttpOnly Cookie（ブラウザが自動で送る）")
          @CookieValue(name = RefreshTokenCookies.NAME, required = false)
          String refreshToken) {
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
