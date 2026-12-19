package com.example.raisetimeline.post.dto;

import com.example.raisetimeline.user.dto.UserSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/** 投稿オブジェクト（docs/05_api.md 2章）。 */
public record PostResponse(
    long id,
    String content,
    List<PostImageResponse> images,
    UserSummary author,
    long likeCount,
    long commentCount,
    boolean likedByMe,
    boolean isMine,
    Instant createdAt,
    @Schema(description = "最後に編集した日時。編集していなければ null", nullable = true) Instant editedAt) {

  /** 投稿の画像（F04）。sortOrder は選んだ順（0〜3）。width・height は表示のレイアウトずれ防止に使う。 */
  public record PostImageResponse(String url, int sortOrder, int width, int height) {}
}
