package com.example.raisetimeline.user.dto;

import com.example.raisetimeline.user.User;

/**
 * ユーザ一覧オブジェクト（docs/05_api.md 2章。いいねしたユーザ・フォロー中・フォロワー・ユーザ検索で共通）。
 *
 * <p>isFollowing・isFollowedBy はフォロー機能（F10、M6）で埋める。それまでは常に false。
 */
public record UserListItem(
    String username,
    String displayName,
    String avatarUrl,
    String bio,
    boolean isMe,
    boolean isFollowing,
    boolean isFollowedBy) {

  public static UserListItem of(User user, long viewerId) {
    UserSummary summary = UserSummary.from(user);
    return new UserListItem(
        summary.username(),
        summary.displayName(),
        summary.avatarUrl(),
        user.getBio(),
        user.getId() == viewerId,
        false,
        false);
  }
}
