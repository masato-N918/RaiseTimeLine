package com.example.raisetimeline.comment.dto;

import com.example.raisetimeline.comment.Comment;
import com.example.raisetimeline.user.dto.UserSummary;
import java.time.Instant;

/** コメントオブジェクト（F08 7章）。 */
public record CommentResponse(
    long id, long postId, String content, UserSummary author, boolean isMine, Instant createdAt) {

  /** comment の投稿者は取得済み（JOIN FETCH など）の前提。投稿は id だけ使うので読み込まない。 */
  public static CommentResponse of(Comment comment, long viewerId) {
    return new CommentResponse(
        comment.getId(),
        comment.getPost().getId(),
        comment.getContent(),
        UserSummary.from(comment.getAuthor()),
        comment.isWrittenBy(viewerId),
        comment.getCreatedAt());
  }
}
