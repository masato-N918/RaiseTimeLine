package com.example.raisetimeline.post.dto;

/** GET /api/v1/timeline/new-count のレスポンス（F06）。count は最大 100。 */
public record NewPostCountResponse(int count) {}
