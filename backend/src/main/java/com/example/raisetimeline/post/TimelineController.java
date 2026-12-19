package com.example.raisetimeline.post;

import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.config.openapi.OpenApiConfig;
import com.example.raisetimeline.post.dto.NewPostCountResponse;
import com.example.raisetimeline.post.dto.PostResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** タイムライン API（docs/05_api.md A20・A21、F06）。type は all（すべて）か following（フォロー中）。 */
@Tag(name = OpenApiConfig.TAG_TIMELINE)
@RestController
@RequestMapping("/api/v1/timeline")
public class TimelineController {

  private final PostService postService;

  public TimelineController(PostService postService) {
    this.postService = postService;
  }

  /** A20: タイムライン。cursor は前回の nextCursor（投稿 id）。 */
  @Operation(
      operationId = "getTimeline",
      summary = "A20: タイムライン",
      description = "新しい順。type は all（すべて）か following（フォロー中）（F06）。")
  @GetMapping
  public PageResponse<PostResponse> timeline(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "all") String type,
      @RequestParam(required = false) @Positive(message = "cursor が正しくありません") Long cursor,
      @RequestParam(defaultValue = "20")
          @Min(value = 1, message = "limit は1〜50で指定してください")
          @Max(value = 50, message = "limit は1〜50で指定してください")
          int limit) {
    return postService.timeline(
        Long.parseLong(jwt.getSubject()), TimelineType.parse(type), cursor, limit);
  }

  /** A21: since（最後に取得したタイムラインの先頭の投稿 id）より新しい、他のユーザの投稿の数。最大 100。 自分の投稿は、投稿した時点で画面の一覧に入っているので数えない。 */
  @Operation(
      operationId = "countNewPosts",
      summary = "A21: 新着の投稿の数",
      description = "since（取得済みのタイムラインの先頭の投稿 id）より新しい、他のユーザの投稿の数。最大 100（F06）。")
  @GetMapping("/new-count")
  public NewPostCountResponse newCount(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "all") String type,
      @RequestParam @Min(value = 0, message = "since が正しくありません") long since) {
    return new NewPostCountResponse(
        postService.countNewerThan(
            Long.parseLong(jwt.getSubject()), TimelineType.parse(type), since));
  }
}
