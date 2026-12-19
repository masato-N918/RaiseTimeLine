package com.example.raisetimeline.comment;

import com.example.raisetimeline.comment.dto.CommentResponse;
import com.example.raisetimeline.comment.dto.CreateCommentRequest;
import com.example.raisetimeline.comment.dto.CreateCommentResponse;
import com.example.raisetimeline.comment.dto.DeleteCommentResponse;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.config.openapi.ApiErrors;
import com.example.raisetimeline.config.openapi.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** コメント API（docs/05_api.md A40〜A42、F08）。 */
@Tag(name = OpenApiConfig.TAG_COMMENT)
@RestController
@RequestMapping("/api/v1")
public class CommentController {

  private final CommentService commentService;

  public CommentController(CommentService commentService) {
    this.commentService = commentService;
  }

  /** A40: コメント一覧（古い順）。cursor は前回の nextCursor（コメント id）。 */
  @Operation(operationId = "listComments", summary = "A40: コメント一覧", description = "古い順（F08）。")
  @ApiErrors(ErrorCode.POST_NOT_FOUND)
  @GetMapping("/posts/{postId}/comments")
  public PageResponse<CommentResponse> list(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable long postId,
      @RequestParam(required = false) @Positive(message = "cursor が正しくありません") Long cursor,
      @RequestParam(defaultValue = "20")
          @Min(value = 1, message = "limit は1〜50で指定してください")
          @Max(value = 50, message = "limit は1〜50で指定してください")
          int limit) {
    return commentService.list(userId(jwt), postId, cursor, limit);
  }

  /** A41: コメントする。 */
  @Operation(
      operationId = "createComment",
      summary = "A41: コメントする",
      description = "作成したコメントと、投稿のコメント数を返す（F08）。")
  @ApiResponse(responseCode = "201", description = "作成したコメント")
  @ApiErrors(ErrorCode.POST_NOT_FOUND)
  @PostMapping(path = "/posts/{postId}/comments", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<CreateCommentResponse> create(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable long postId,
      @RequestBody CreateCommentRequest request) {
    CreateCommentResponse created = commentService.create(userId(jwt), postId, request.content());
    return ResponseEntity.created(
            URI.create("/api/v1/posts/" + postId + "/comments/" + created.comment().id()))
        .body(created);
  }

  /** A42: コメントの削除（本人のみ）。削除後のコメント数を返す。 */
  @Operation(
      operationId = "deleteComment",
      summary = "A42: コメントの削除",
      description = "本人のみ。削除後の投稿のコメント数を返す（F08）。")
  @ApiErrors({ErrorCode.FORBIDDEN, ErrorCode.COMMENT_NOT_FOUND})
  @DeleteMapping("/comments/{commentId}")
  public DeleteCommentResponse delete(
      @AuthenticationPrincipal Jwt jwt, @PathVariable long commentId) {
    return commentService.delete(userId(jwt), commentId);
  }

  private static long userId(Jwt jwt) {
    return Long.parseLong(jwt.getSubject());
  }
}
