package com.example.raisetimeline.post;

import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.config.openapi.ApiErrors;
import com.example.raisetimeline.config.openapi.OpenApiConfig;
import com.example.raisetimeline.post.dto.PostResponse;
import com.example.raisetimeline.post.dto.UpdatePostRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 投稿 API（docs/05_api.md A10〜A13）。 */
@Tag(name = OpenApiConfig.TAG_POST)
@RestController
@RequestMapping("/api/v1/posts")
public class PostController {

  private final PostService postService;

  public PostController(PostService postService) {
    this.postService = postService;
  }

  /** A10: 投稿（F03）。画像（F04）と同時に送れるように multipart/form-data で受け取る。 */
  @Operation(
      operationId = "createPost",
      summary = "A10: 投稿",
      description = "本文と画像（F04）を multipart/form-data で送る。本文と画像のどちらか一方は必須（F03）。")
  @ApiResponse(responseCode = "201", description = "作成した投稿")
  @ApiErrors({
    ErrorCode.TOO_MANY_IMAGES,
    ErrorCode.UNSUPPORTED_IMAGE_TYPE,
    ErrorCode.IMAGE_TOO_LARGE,
    ErrorCode.STORAGE_ERROR
  })
  @io.swagger.v3.oas.annotations.parameters.RequestBody(
      content =
          @Content(
              mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
              schema = @Schema(implementation = CreatePostForm.class)))
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<PostResponse> create(
      @AuthenticationPrincipal Jwt jwt,
      @Parameter(hidden = true) @RequestParam(name = "content", required = false) String content,
      @Parameter(hidden = true) @RequestParam(name = "images", required = false)
          List<MultipartFile> images)
      throws IOException {
    List<byte[]> files = new ArrayList<>();
    for (MultipartFile image : images == null ? List.<MultipartFile>of() : images) {
      files.add(image.getBytes());
    }
    PostResponse post = postService.create(userId(jwt), content, files);
    return ResponseEntity.created(URI.create("/api/v1/posts/" + post.id())).body(post);
  }

  /** A11: 投稿 1 件（F03）。 */
  @Operation(operationId = "getPost", summary = "A11: 投稿 1 件")
  @ApiErrors(ErrorCode.POST_NOT_FOUND)
  @GetMapping("/{postId}")
  public PostResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long postId) {
    return postService.get(userId(jwt), postId);
  }

  /** A12: 投稿の編集（F05、本人のみ）。 */
  @Operation(
      operationId = "updatePost",
      summary = "A12: 投稿の編集",
      description = "本文だけ変えられる。本人のみ（F05）。")
  @ApiErrors({ErrorCode.FORBIDDEN, ErrorCode.POST_NOT_FOUND})
  @PatchMapping(path = "/{postId}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public PostResponse update(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable long postId,
      @RequestBody UpdatePostRequest request) {
    return postService.update(userId(jwt), postId, request.content());
  }

  /** A13: 投稿の削除（F05、本人のみ）。 */
  @Operation(operationId = "deletePost", summary = "A13: 投稿の削除", description = "本人のみ（F05）。")
  @ApiResponse(responseCode = "204", description = "削除した")
  @ApiErrors({ErrorCode.FORBIDDEN, ErrorCode.POST_NOT_FOUND})
  @DeleteMapping("/{postId}")
  public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long postId) {
    postService.delete(userId(jwt), postId);
    return ResponseEntity.noContent().build();
  }

  /** A10 の multipart/form-data の中身（API 仕様書に載せるためだけの型）。 */
  @Schema(name = "CreatePostForm")
  record CreatePostForm(
      @Schema(description = "本文（280 文字まで。画像があれば省略できる）") String content,
      @ArraySchema(
              arraySchema = @Schema(description = "画像（JPEG・PNG・GIF・WebP、1 枚 5MB 以下、4 枚まで。送った順に並ぶ）"),
              schema = @Schema(type = "string", format = "binary"))
          List<String> images) {}

  private static long userId(Jwt jwt) {
    return Long.parseLong(jwt.getSubject());
  }
}
