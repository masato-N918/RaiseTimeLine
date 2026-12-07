package com.example.raisetimeline.auth.dto;

import com.example.raisetimeline.user.dto.UserSummary;

/** 登録・ログインのレスポンス。expiresIn はトークンの有効期間（秒）。 */
public record AuthResponse(String accessToken, long expiresIn, UserSummary user) {}
