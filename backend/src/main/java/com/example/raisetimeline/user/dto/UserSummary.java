package com.example.raisetimeline.user.dto;

import com.example.raisetimeline.user.User;

/** ユーザの概要（登録・ログイン・me のレスポンスで使う）。 */
public record UserSummary(String username, String displayName, String avatarUrl) {

  public static UserSummary from(User user) {
    // avatarUrl は画像機能（F09）で avatar_key から組み立てる。今は常に null
    return new UserSummary(user.getUsername(), user.getDisplayName(), null);
  }
}
