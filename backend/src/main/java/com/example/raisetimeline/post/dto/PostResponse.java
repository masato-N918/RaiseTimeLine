package com.example.raisetimeline.post.dto;

import com.example.raisetimeline.user.dto.UserSummary;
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
    Instant editedAt) {

  /** 投稿の画像（F04 で使う。今は常に空）。 */
  public record PostImageResponse(String url, int sortOrder, int width, int height) {}
}
