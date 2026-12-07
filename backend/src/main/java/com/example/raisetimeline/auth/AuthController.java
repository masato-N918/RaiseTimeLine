package com.example.raisetimeline.auth;

import com.example.raisetimeline.auth.dto.AuthResponse;
import com.example.raisetimeline.auth.dto.LoginRequest;
import com.example.raisetimeline.auth.dto.RegisterRequest;
import com.example.raisetimeline.user.dto.UserSummary;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 認証 API（docs/05_api.md A01〜A03）。 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  /** A01: ユーザ登録（F01）。 */
  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
    return authService.register(request);
  }

  /** A02: ログイン（F02）。 */
  @PostMapping("/login")
  public AuthResponse login(@Valid @RequestBody LoginRequest request) {
    return authService.login(request);
  }

  /** A03: ログイン中のユーザ（F02）。 */
  @GetMapping("/me")
  public UserSummary me(@AuthenticationPrincipal Jwt jwt) {
    return authService.me(Long.parseLong(jwt.getSubject()));
  }
}
