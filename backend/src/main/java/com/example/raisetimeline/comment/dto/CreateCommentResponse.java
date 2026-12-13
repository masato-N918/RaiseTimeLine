package com.example.raisetimeline.comment.dto;

/** POST /api/v1/posts/{postId}/comments のレスポンス（F08）。commentCount は投稿後の件数。 */
public record CreateCommentResponse(CommentResponse comment, long commentCount) {}
