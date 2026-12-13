package com.example.raisetimeline.like.dto;

/** PUT・DELETE /api/v1/posts/{postId}/likes/me のレスポンス（F07）。 */
public record LikeStatusResponse(long postId, long likeCount, boolean likedByMe) {}
