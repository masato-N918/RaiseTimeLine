package com.example.raisetimeline.post;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.post.dto.NewPostCountResponse;
import com.example.raisetimeline.post.dto.PostResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * タイムライン API（docs/05_api.md A20・A21、F06）。
 *
 * <p>「フォロー中」（type=following）はフォロー機能（F10、M6）と一緒に作る。それまでは 400 を返す。
 */
@RestController
@RequestMapping("/api/v1/timeline")
public class TimelineController {

  private static final String TYPE_ALL = "all";

  private final PostService postService;

  public TimelineController(PostService postService) {
    this.postService = postService;
  }

  /** A20: タイムライン。cursor は前回の nextCursor（投稿 id）。 */
  @GetMapping
  public PageResponse<PostResponse> timeline(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = TYPE_ALL) String type,
      @RequestParam(required = false) @Positive(message = "cursor が正しくありません") Long cursor,
      @RequestParam(defaultValue = "20")
          @Min(value = 1, message = "limit は1〜50で指定してください")
          @Max(value = 50, message = "limit は1〜50で指定してください")
          int limit) {
    requireAll(type);
    return postService.timeline(Long.parseLong(jwt.getSubject()), cursor, limit);
  }

  /** A21: since（最後に取得したタイムラインの先頭の投稿 id）より新しい、他のユーザの投稿の数。最大 100。 自分の投稿は、投稿した時点で画面の一覧に入っているので数えない。 */
  @GetMapping("/new-count")
  public NewPostCountResponse newCount(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = TYPE_ALL) String type,
      @RequestParam @Min(value = 0, message = "since が正しくありません") long since) {
    requireAll(type);
    return new NewPostCountResponse(
        postService.countNewerThan(Long.parseLong(jwt.getSubject()), since));
  }

  private static void requireAll(String type) {
    if (!TYPE_ALL.equals(type)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          List.of(new FieldErrorDetail("type", "type は all を指定してください")));
    }
  }
}
