package com.example.raisetimeline.user.dto;

import com.example.raisetimeline.storage.ImageStorage;
import com.example.raisetimeline.user.User;

/** ユーザの概要（登録・ログイン・me のレスポンスで使う）。 */
public record UserSummary(String username, String displayName, String avatarUrl) {

  /** avatarUrl は avatar_key から組み立てる。未設定なら null（画面で既定のアイコンを出す）。 */
  public static UserSummary from(User user, ImageStorage imageStorage) {
    return new UserSummary(
        user.getUsername(), user.getDisplayName(), imageStorage.urlFor(user.getAvatarKey()));
  }
}
