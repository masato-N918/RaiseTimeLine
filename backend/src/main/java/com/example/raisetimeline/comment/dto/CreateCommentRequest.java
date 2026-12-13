package com.example.raisetimeline.comment.dto;

/** POST /api/v1/posts/{postId}/comments のリクエスト（F08）。本文のチェックは CommentContentPolicy で行う。 */
public record CreateCommentRequest(String content) {}
