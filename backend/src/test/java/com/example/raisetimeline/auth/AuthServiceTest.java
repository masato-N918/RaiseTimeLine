package com.example.raisetimeline.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.raisetimeline.auth.dto.AuthResult;
import com.example.raisetimeline.auth.dto.LoginRequest;
import com.example.raisetimeline.auth.dto.RegisterRequest;
import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.storage.InMemoryImageStorage;
import com.example.raisetimeline.user.User;
import com.example.raisetimeline.user.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

  @Mock UserRepository userRepository;
  @Mock JwtService jwtService;
  @Mock RefreshTokenService refreshTokenService;

  // テストを速くするため、強度を最小にした実物の BCrypt を使う
  final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

  AuthService authService;

  @BeforeEach
  void setUp() {
    authService =
        new AuthService(
            userRepository,
            passwordEncoder,
            jwtService,
            refreshTokenService,
            new InMemoryImageStorage());
  }

  @Test
  void registerNormalizesAndHashesPassword() {
    when(userRepository.saveAndFlush(any(User.class)))
        .thenAnswer(inv -> withId(inv.getArgument(0)));
    when(jwtService.issue(anyLong())).thenReturn("token");
    when(jwtService.expiresInSeconds()).thenReturn(900L);
    when(refreshTokenService.issue(any(User.class))).thenReturn("refresh");

    AuthResult result =
        authService.register(
            new RegisterRequest("Taro_Dev", " たろう ", "Taro@Example.com", "passw0rd123"));

    ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
    verify(userRepository).saveAndFlush(captor.capture());
    User saved = captor.getValue();
    assertThat(saved.getUsername()).isEqualTo("taro_dev");
    assertThat(saved.getEmail()).isEqualTo("taro@example.com");
    assertThat(saved.getDisplayName()).isEqualTo("たろう");
    assertThat(saved.getPasswordHash()).isNotEqualTo("passw0rd123");
    assertThat(passwordEncoder.matches("passw0rd123", saved.getPasswordHash())).isTrue();

    assertThat(result.body().accessToken()).isEqualTo("token");
    assertThat(result.body().expiresIn()).isEqualTo(900L);
    assertThat(result.body().user().username()).isEqualTo("taro_dev");
    assertThat(result.refreshToken()).isEqualTo("refresh");
  }

  @Test
  void registerRejectsTakenUsernameIgnoringCase() {
    when(userRepository.existsByUsername("taro_dev")).thenReturn(true);

    assertThatThrownBy(() ->
            authService.register(
                new RegisterRequest("TARO_DEV", "たろう", "new@example.com", "passw0rd123")))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.USERNAME_TAKEN));
    verify(userRepository, never()).saveAndFlush(any());
  }

  @Test
  void registerRejectsTakenEmail() {
    when(userRepository.existsByEmail("taro@example.com")).thenReturn(true);

    assertThatThrownBy(() ->
            authService.register(
                new RegisterRequest("taro_dev", "たろう", "TARO@example.com", "passw0rd123")))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.EMAIL_TAKEN));
  }

  @Test
  void loginSucceedsWithCorrectPassword() {
    User user =
        withId(
            new User("taro_dev", "たろう", "taro@example.com", passwordEncoder.encode("passw0rd123")));
    when(userRepository.findByEmail("taro@example.com")).thenReturn(Optional.of(user));
    when(jwtService.issue(1L)).thenReturn("token");
    when(refreshTokenService.issue(user)).thenReturn("refresh");

    AuthResult result = authService.login(new LoginRequest("Taro@Example.com", "passw0rd123"));

    assertThat(result.body().accessToken()).isEqualTo("token");
    assertThat(result.body().user().displayName()).isEqualTo("たろう");
    assertThat(result.refreshToken()).isEqualTo("refresh");
  }

  @Test
  void loginFailsWithWrongPassword() {
    User user =
        withId(
            new User("taro_dev", "たろう", "taro@example.com", passwordEncoder.encode("passw0rd123")));
    when(userRepository.findByEmail("taro@example.com")).thenReturn(Optional.of(user));

    assertThatThrownBy(() -> authService.login(new LoginRequest("taro@example.com", "wrong0pass")))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
    verify(refreshTokenService, never()).issue(any());
  }

  @Test
  void refreshIssuesNewAccessTokenForRotatedUser() {
    User user = withId(new User("taro_dev", "たろう", "taro@example.com", "h"));
    when(refreshTokenService.rotate("old"))
        .thenReturn(new RefreshTokenService.Rotated(user, "new"));
    when(jwtService.issue(1L)).thenReturn("token");

    AuthResult result = authService.refresh("old");

    assertThat(result.body().accessToken()).isEqualTo("token");
    assertThat(result.body().user().username()).isEqualTo("taro_dev");
    assertThat(result.refreshToken()).isEqualTo("new");
  }

  @Test
  void loginFailsWithUnknownEmailWithSameError() {
    when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

    assertThatThrownBy(
            () -> authService.login(new LoginRequest("nobody@example.com", "passw0rd123")))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
  }

  @Test
  void meFailsWhenUserNoLongerExists() {
    when(userRepository.findById(99L)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> authService.me(99L))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
  }

  private static User withId(User user) {
    ReflectionTestUtils.setField(user, "id", 1L);
    return user;
  }
}
