package com.example.raisetimeline.post.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** PATCH /api/v1/posts/{postId} のリクエスト（F05）。本文のチェックは PostContentPolicy で行う。 */
public record UpdatePostRequest(
    @Schema(description = "本文（280 文字まで。画像がない投稿では空にできない）") String content) {}
