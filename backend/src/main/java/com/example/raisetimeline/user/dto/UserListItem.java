package com.example.raisetimeline.user.dto;

import com.example.raisetimeline.storage.ImageStorage;
import com.example.raisetimeline.user.User;

/**
 * ユーザ一覧オブジェクト（docs/05_api.md 2章。いいねしたユーザ・フォロー中・フォロワー・ユーザ検索で共通）。
 *
 * <p>isMe・isFollowing・isFollowedBy は「一覧の持ち主」ではなく「見ている人」から見た関係（F10 7章）。一覧は {@link
 * com.example.raisetimeline.user.UserListAssembler} でまとめて作る。
 */
public record UserListItem(
    String username,
    String displayName,
    String avatarUrl,
    String bio,
    boolean isMe,
    boolean isFollowing,
    boolean isFollowedBy) {

  public static UserListItem of(
      User user,
      long viewerId,
      boolean isFollowing,
      boolean isFollowedBy,
      ImageStorage imageStorage) {
    UserSummary summary = UserSummary.from(user, imageStorage);
    return new UserListItem(
        summary.username(),
        summary.displayName(),
        summary.avatarUrl(),
        user.getBio(),
        user.getId() == viewerId,
        isFollowing,
        isFollowedBy);
  }
}
