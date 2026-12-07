package com.example.raisetimeline.auth;

import com.example.raisetimeline.auth.dto.AuthResponse;
import com.example.raisetimeline.auth.dto.LoginRequest;
import com.example.raisetimeline.auth.dto.RegisterRequest;
import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.user.User;
import com.example.raisetimeline.user.UserRepository;
import com.example.raisetimeline.user.dto.UserSummary;
import java.util.Locale;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** ユーザ登録（F01）とログイン（F02）。 */
@Service
public class AuthService {

  static final String USERNAME_UNIQUE_CONSTRAINT = "users_username_key";
  static final String EMAIL_UNIQUE_CONSTRAINT = "users_email_key";

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;

  /** ユーザが見つからないときも BCrypt の照合を行い、応答時間で登録の有無が分からないようにする。 */
  private final String dummyPasswordHash;

  public AuthService(
      UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing-0");
  }

  @Transactional
  public AuthResponse register(RegisterRequest request) {
    String username = normalize(request.username());
    String email = normalize(request.email());

    if (userRepository.existsByUsername(username)) {
      throw new ApiException(ErrorCode.USERNAME_TAKEN);
    }
    if (userRepository.existsByEmail(email)) {
      throw new ApiException(ErrorCode.EMAIL_TAKEN);
    }

    User user =
        new User(
            username, request.displayName(), email, passwordEncoder.encode(request.password()));
    try {
      user = userRepository.saveAndFlush(user);
    } catch (DataIntegrityViolationException ex) {
      // 同時に同じ username・email で登録された場合は、DB の一意制約で検出する
      throw translateUniqueViolation(ex);
    }
    return toAuthResponse(user);
  }

  @Transactional(readOnly = true)
  public AuthResponse login(LoginRequest request) {
    Optional<User> user = userRepository.findByEmail(normalize(request.email()));
    String hash = user.map(User::getPasswordHash).orElse(dummyPasswordHash);
    boolean matches = passwordEncoder.matches(request.password(), hash);
    if (user.isEmpty() || !matches) {
      throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
    }
    return toAuthResponse(user.get());
  }

  @Transactional(readOnly = true)
  public UserSummary me(long userId) {
    // トークンは有効でもユーザが存在しない場合は、未認証として扱う
    return userRepository
        .findById(userId)
        .map(UserSummary::from)
        .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
  }

  private AuthResponse toAuthResponse(User user) {
    return new AuthResponse(
        jwtService.issue(user.getId()), jwtService.expiresInSeconds(), UserSummary.from(user));
  }

  private static String normalize(String value) {
    return value.strip().toLowerCase(Locale.ROOT);
  }

  private static RuntimeException translateUniqueViolation(DataIntegrityViolationException ex) {
    Throwable cause = ex;
    while (cause != null) {
      if (cause instanceof ConstraintViolationException cve) {
        String name = cve.getConstraintName();
        if (USERNAME_UNIQUE_CONSTRAINT.equals(name)) {
          return new ApiException(ErrorCode.USERNAME_TAKEN);
        }
        if (EMAIL_UNIQUE_CONSTRAINT.equals(name)) {
          return new ApiException(ErrorCode.EMAIL_TAKEN);
        }
      }
      cause = cause.getCause();
    }
    return ex;
  }
}
