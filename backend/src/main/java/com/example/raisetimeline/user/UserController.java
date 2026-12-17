package com.example.raisetimeline.user;

import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.post.dto.PostResponse;
import com.example.raisetimeline.user.dto.AvatarResponse;
import com.example.raisetimeline.user.dto.ProfileResponse;
import com.example.raisetimeline.user.dto.UpdateProfileRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * プロフィール API（docs/05_api.md A50〜A54、F09）。
 *
 * <p>「me」は予約ユーザ名（F01 5章）なので、/users/me と /users/{username} が同じユーザを指すことはない。
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

  private final UserService userService;

  public UserController(UserService userService) {
    this.userService = userService;
  }

  /** A50: プロフィール。 */
  @GetMapping("/{username}")
  public ProfileResponse profile(@AuthenticationPrincipal Jwt jwt, @PathVariable String username) {
    return userService.getProfile(userId(jwt), username);
  }

  /** A51: ユーザの投稿一覧。cursor は前回の nextCursor（投稿 id）。 */
  @GetMapping("/{username}/posts")
  public PageResponse<PostResponse> posts(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String username,
      @RequestParam(required = false) @Positive(message = "cursor が正しくありません") Long cursor,
      @RequestParam(defaultValue = "20")
          @Min(value = 1, message = "limit は1〜50で指定してください")
          @Max(value = 50, message = "limit は1〜50で指定してください")
          int limit) {
    return userService.posts(userId(jwt), username, cursor, limit);
  }

  /** A52: 自分の表示名・自己紹介を変える。 */
  @PatchMapping("/me")
  public ProfileResponse updateMe(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
    return userService.updateMe(userId(jwt), request);
  }

  /** A53: 自分のアイコンを変える（multipart の avatar）。 */
  @PutMapping(path = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public AvatarResponse changeAvatar(
      @AuthenticationPrincipal Jwt jwt, @RequestPart("avatar") MultipartFile avatar)
      throws IOException {
    return userService.changeAvatar(userId(jwt), avatar.getBytes());
  }

  /** A54: 自分のアイコンを既定に戻す。 */
  @DeleteMapping("/me/avatar")
  public ResponseEntity<Void> deleteAvatar(@AuthenticationPrincipal Jwt jwt) {
    userService.deleteAvatar(userId(jwt));
    return ResponseEntity.noContent().build();
  }

  private static long userId(Jwt jwt) {
    return Long.parseLong(jwt.getSubject());
  }
}
