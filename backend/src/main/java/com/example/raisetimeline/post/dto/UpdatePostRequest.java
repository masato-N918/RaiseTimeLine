package com.example.raisetimeline.post.dto;

/** PATCH /api/v1/posts/{postId} のリクエスト（F05）。本文のチェックは PostContentPolicy で行う。 */
public record UpdatePostRequest(String content) {}
