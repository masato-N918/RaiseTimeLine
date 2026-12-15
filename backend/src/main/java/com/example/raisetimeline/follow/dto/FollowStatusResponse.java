package com.example.raisetimeline.follow.dto;

/** PUT・DELETE /users/{username}/follow のレスポンス（F10 7章）。関係は見ている人から見た値。 */
public record FollowStatusResponse(
    String username, boolean isFollowing, boolean isFollowedBy, long followerCount) {}
