package com.example.raisetimeline.user.dto;

/** アイコン変更の結果（PUT /api/v1/users/me/avatar、F09 7章）。 */
public record AvatarResponse(String avatarUrl) {}
