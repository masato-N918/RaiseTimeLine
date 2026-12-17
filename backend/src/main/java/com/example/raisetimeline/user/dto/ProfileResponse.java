package com.example.raisetimeline.user.dto;

import com.example.raisetimeline.follow.ProfileFollowStats;
import com.example.raisetimeline.storage.ImageStorage;
import com.example.raisetimeline.user.User;
import java.time.Instant;

/**
 * プロフィール（GET /api/v1/users/{username}、F09 7章）。
 *
 * <p>isFollowing・isFollowedBy は見ている人から見た関係（相手が自分をフォローしていれば isFollowedBy）。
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

  public static ProfileResponse of(
      User user,
      long postCount,
      ProfileFollowStats follow,
      long viewerId,
      ImageStorage imageStorage) {
    UserSummary summary = UserSummary.from(user, imageStorage);
    return new ProfileResponse(
        summary.username(),
        summary.displayName(),
        user.getBio(),
        summary.avatarUrl(),
        user.getCreatedAt(),
        postCount,
        follow.getFollowingCount(),
        follow.getFollowerCount(),
        user.getId() == viewerId,
        follow.getFollowing(),
        follow.getFollowedBy());
  }
}
