package com.example.raisetimeline.comment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** POST /api/v1/posts/{postId}/comments のリクエスト（F08）。本文のチェックは CommentContentPolicy で行う。 */
public record CreateCommentRequest(@Schema(description = "本文（1〜280 文字）") String content) {}
