package com.example.raisetimeline.auth.dto;

import com.example.raisetimeline.user.dto.UserSummary;
import io.swagger.v3.oas.annotations.media.Schema;

/** 登録・ログインのレスポンス。expiresIn はトークンの有効期間（秒）。 */
public record AuthResponse(
    @Schema(description = "Authorization: Bearer に付けるアクセストークン（JWT）") String accessToken,
    @Schema(description = "accessToken の有効期間（秒）", example = "900") long expiresIn,
    UserSummary user) {}
