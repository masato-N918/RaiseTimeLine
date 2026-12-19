package com.example.raisetimeline.like;

import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.config.openapi.ApiErrors;
import com.example.raisetimeline.config.openapi.OpenApiConfig;
import com.example.raisetimeline.like.dto.LikeStatusResponse;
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
 * いいね API（docs/05_api.md A30〜A32、F07）。
 *
 * <p>POST ではなく PUT / DELETE にして、何度送っても結果が同じ（冪等）になるようにしている（docs/05_api.md 3章の設計メモ）。
 */
@Tag(name = OpenApiConfig.TAG_LIKE)
@RestController
@RequestMapping("/api/v1/posts/{postId}/likes")
public class LikeController {

  private final LikeService likeService;

  public LikeController(LikeService likeService) {
    this.likeService = likeService;
  }

  /** A30: いいねする。 */
  @Operation(
      operationId = "likePost",
      summary = "A30: いいねする",
      description = "いいね済みでも成功し、件数は増えない（冪等、F07）。")
  @ApiErrors(ErrorCode.POST_NOT_FOUND)
  @PutMapping("/me")
  public LikeStatusResponse like(@AuthenticationPrincipal Jwt jwt, @PathVariable long postId) {
    return likeService.like(userId(jwt), postId);
  }

  /** A31: いいねを取り消す。 */
  @Operation(
      operationId = "unlikePost",
      summary = "A31: いいねを取り消す",
      description = "いいねしていなくても成功する（冪等、F07）。")
  @ApiErrors(ErrorCode.POST_NOT_FOUND)
  @DeleteMapping("/me")
  public LikeStatusResponse unlike(@AuthenticationPrincipal Jwt jwt, @PathVariable long postId) {
    return likeService.unlike(userId(jwt), postId);
  }

  /** A32: いいねしたユーザ一覧。cursor は前回の nextCursor。 */
  @Operation(operationId = "listLikers", summary = "A32: いいねしたユーザ一覧")
  @ApiErrors(ErrorCode.POST_NOT_FOUND)
  @GetMapping
  public PageResponse<UserListItem> likers(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable long postId,
      @RequestParam(required = false) String cursor,
      @RequestParam(defaultValue = "20")
          @Min(value = 1, message = "limit は1〜50で指定してください")
          @Max(value = 50, message = "limit は1〜50で指定してください")
          int limit) {
    return likeService.likers(userId(jwt), postId, cursor, limit);
  }

  private static long userId(Jwt jwt) {
    return Long.parseLong(jwt.getSubject());
  }
}
