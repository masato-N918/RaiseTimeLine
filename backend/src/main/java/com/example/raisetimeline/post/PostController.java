package com.example.raisetimeline.post;

import com.example.raisetimeline.post.dto.PostResponse;
import com.example.raisetimeline.post.dto.UpdatePostRequest;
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
@RestController
@RequestMapping("/api/v1/posts")
public class PostController {

  private final PostService postService;

  public PostController(PostService postService) {
    this.postService = postService;
  }

  /** A10: 投稿（F03）。画像（F04）と同時に送れるように multipart/form-data で受け取る。 */
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<PostResponse> create(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(name = "content", required = false) String content,
      @RequestParam(name = "images", required = false) List<MultipartFile> images)
      throws IOException {
    List<byte[]> files = new ArrayList<>();
    for (MultipartFile image : images == null ? List.<MultipartFile>of() : images) {
      files.add(image.getBytes());
    }
    PostResponse post = postService.create(userId(jwt), content, files);
    return ResponseEntity.created(URI.create("/api/v1/posts/" + post.id())).body(post);
  }

  /** A11: 投稿 1 件（F03）。 */
  @GetMapping("/{postId}")
  public PostResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long postId) {
    return postService.get(userId(jwt), postId);
  }

  /** A12: 投稿の編集（F05、本人のみ）。 */
  @PatchMapping(path = "/{postId}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public PostResponse update(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable long postId,
      @RequestBody UpdatePostRequest request) {
    return postService.update(userId(jwt), postId, request.content());
  }

  /** A13: 投稿の削除（F05、本人のみ）。 */
  @DeleteMapping("/{postId}")
  public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long postId) {
    postService.delete(userId(jwt), postId);
    return ResponseEntity.noContent().build();
  }

  private static long userId(Jwt jwt) {
    return Long.parseLong(jwt.getSubject());
  }
}
