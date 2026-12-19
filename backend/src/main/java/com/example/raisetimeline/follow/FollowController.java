package com.example.raisetimeline.follow;

import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.config.openapi.ApiErrors;
import com.example.raisetimeline.config.openapi.OpenApiConfig;
import com.example.raisetimeline.follow.dto.FollowStatusResponse;
import com.example.raisetimeline.user.dto.UserListItem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * フォロー API（docs/05_api.md A60〜A63、F10）。
 *
 * <p>POST ではなく PUT / DELETE にして、何度送っても結果が同じ（冪等）になるようにしている（いいねと同じ）。
 */
@Tag(name = OpenApiConfig.TAG_FOLLOW)
@RestController
@RequestMapping("/api/v1/users/{username}")
public class FollowController {

  private final FollowService followService;

  public FollowController(FollowService followService) {
    this.followService = followService;
  }

  /** A60: フォローする。 */
  @Operation(
      operationId = "follow",
      summary = "A60: フォローする",
      description = "フォロー済みでも成功し、件数は増えない（冪等、F10）。")
  @ApiErrors({ErrorCode.CANNOT_FOLLOW_SELF, ErrorCode.USER_NOT_FOUND})
  @PutMapping("/follow")
  public FollowStatusResponse follow(
      @AuthenticationPrincipal Jwt jwt, @PathVariable String username) {
    return followService.follow(userId(jwt), username);
  }

  /** A61: フォローを解除する。 */
  @Operation(
      operationId = "unfollow",
      summary = "A61: フォロー解除",
      description = "フォローしていなくても成功する（冪等、F10）。")
  @ApiErrors({ErrorCode.CANNOT_FOLLOW_SELF, ErrorCode.USER_NOT_FOUND})
  @DeleteMapping("/follow")
  public FollowStatusResponse unfollow(
      @AuthenticationPrincipal Jwt jwt, @PathVariable String username) {
    return followService.unfollow(userId(jwt), username);
  }

  /** A62: フォロー中一覧。cursor は前回の nextCursor。 */
  @Operation(
      operationId = "listFollowing",
      summary = "A62: フォロー中一覧",
      description = "フォローした日時の新しい順（F10）。")
  @ApiErrors(ErrorCode.USER_NOT_FOUND)
  @GetMapping("/following")
  public PageResponse<UserListItem> following(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String username,
      @RequestParam(required = false) String cursor,
      @RequestParam(defaultValue = "20")
          @Min(value = 1, message = "limit は1〜50で指定してください")
          @Max(value = 50, message = "limit は1〜50で指定してください")
          int limit) {
    return followService.following(userId(jwt), username, cursor, limit);
  }

  /** A63: フォロワー一覧。cursor は前回の nextCursor。 */
  @Operation(
      operationId = "listFollowers",
      summary = "A63: フォロワー一覧",
      description = "フォローされた日時の新しい順（F10）。")
  @ApiErrors(ErrorCode.USER_NOT_FOUND)
  @GetMapping("/followers")
  public PageResponse<UserListItem> followers(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String username,
      @RequestParam(required = false) String cursor,
      @RequestParam(defaultValue = "20")
          @Min(value = 1, message = "limit は1〜50で指定してください")
          @Max(value = 50, message = "limit は1〜50で指定してください")
          int limit) {
    return followService.followers(userId(jwt), username, cursor, limit);
  }

  private static long userId(Jwt jwt) {
    return Long.parseLong(jwt.getSubject());
  }
}
