package com.example.raisetimeline.comment.dto;

/** DELETE /api/v1/comments/{commentId} のレスポンス（F08）。commentCount は削除後の件数。 */
public record DeleteCommentResponse(long postId, long commentCount) {}
