package com.example.raisetimeline.user;

import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.config.openapi.ApiErrors;
import com.example.raisetimeline.config.openapi.OpenApiConfig;
import com.example.raisetimeline.post.dto.PostResponse;
import com.example.raisetimeline.user.dto.AvatarResponse;
import com.example.raisetimeline.user.dto.ProfileResponse;
import com.example.raisetimeline.user.dto.UpdateProfileRequest;
import com.example.raisetimeline.user.dto.UserListItem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
 * プロフィール API（docs/05_api.md A50〜A54、F09）とユーザ検索 API（A55、F12）。
 *
 * <p>「me」は予約ユーザ名（F01 5章）なので、/users/me と /users/{username} が同じユーザを指すことはない。
 */
@Tag(name = OpenApiConfig.TAG_USER)
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

  private final UserService userService;

  public UserController(UserService userService) {
    this.userService = userService;
  }

  /**
   * A55: ユーザ検索。q は前後の空白と先頭の @ を除いて 1〜50 文字。cursor は前回の nextCursor。
   *
   * <p>パスを /users/search にしないのは、search というユーザ名の GET /users/{username} とぶつかるため（F12 7章）。
   */
  @Operation(
      operationId = "searchUsers",
      summary = "A55: ユーザ検索",
      description =
          "ユーザID・表示名の大文字小文字を区別しない部分一致。username の完全一致 → 前方一致 → その他の順、同じ順位は username"
              + " の昇順。自分も含む（F12）。")
  @GetMapping
  public PageResponse<UserListItem> search(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam String q,
      @RequestParam(required = false) String cursor,
      @RequestParam(defaultValue = "20")
          @Min(value = 1, message = "limit は1〜50で指定してください")
          @Max(value = 50, message = "limit は1〜50で指定してください")
          int limit) {
    return userService.search(userId(jwt), q, cursor, limit);
  }

  /** A50: プロフィール。 */
  @Operation(operationId = "getProfile", summary = "A50: プロフィール")
  @ApiErrors(ErrorCode.USER_NOT_FOUND)
  @GetMapping("/{username}")
  public ProfileResponse profile(@AuthenticationPrincipal Jwt jwt, @PathVariable String username) {
    return userService.getProfile(userId(jwt), username);
  }

  /** A51: ユーザの投稿一覧。cursor は前回の nextCursor（投稿 id）。 */
  @Operation(operationId = "listUserPosts", summary = "A51: ユーザの投稿一覧", description = "新しい順（F09）。")
  @ApiErrors(ErrorCode.USER_NOT_FOUND)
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
  @Operation(
      operationId = "updateMyProfile",
      summary = "A52: プロフィール編集",
      description = "表示名・自己紹介を変える（F09）。")
  @PatchMapping("/me")
  public ProfileResponse updateMe(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
    return userService.updateMe(userId(jwt), request);
  }

  /** A53: 自分のアイコンを変える（multipart の avatar）。 */
  @Operation(
      operationId = "changeMyAvatar",
      summary = "A53: アイコン変更",
      description = "multipart/form-data の avatar で送る。JPEG・PNG・WebP、2MB 以下（F09）。")
  @ApiErrors({ErrorCode.UNSUPPORTED_IMAGE_TYPE, ErrorCode.IMAGE_TOO_LARGE, ErrorCode.STORAGE_ERROR})
  @PutMapping(path = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public AvatarResponse changeAvatar(
      @AuthenticationPrincipal Jwt jwt, @RequestPart("avatar") MultipartFile avatar)
      throws IOException {
    return userService.changeAvatar(userId(jwt), avatar.getBytes());
  }

  /** A54: 自分のアイコンを既定に戻す。 */
  @Operation(operationId = "deleteMyAvatar", summary = "A54: アイコンを既定に戻す")
  @ApiResponse(responseCode = "204", description = "既定に戻した")
  @DeleteMapping("/me/avatar")
  public ResponseEntity<Void> deleteAvatar(@AuthenticationPrincipal Jwt jwt) {
    userService.deleteAvatar(userId(jwt));
    return ResponseEntity.noContent().build();
  }

  private static long userId(Jwt jwt) {
    return Long.parseLong(jwt.getSubject());
  }
}
