package com.example.raisetimeline.user.dto;

import com.example.raisetimeline.user.User;
import java.time.Instant;

/**
 * プロフィール（GET /api/v1/users/{username}、F09 7章）。
 *
 * <p>followingCount・followerCount・isFollowing・isFollowedBy はフォロー機能（F10、M6）で埋める。それまでは 0 / false。
 */
public record ProfileResponse(
    String username,
    String displayName,
    String bio,
    String avatarUrl,
    Instant createdAt,
    long postCount,
    long followingCount,
    long followerCount,
    boolean isMe,
    boolean isFollowing,
    boolean isFollowedBy) {

  public static ProfileResponse of(User user, long postCount, long viewerId) {
    UserSummary summary = UserSummary.from(user);
    return new ProfileResponse(
        summary.username(),
        summary.displayName(),
        user.getBio(),
        summary.avatarUrl(),
        user.getCreatedAt(),
        postCount,
        0,
        0,
        user.getId() == viewerId,
        false,
        false);
  }
}
