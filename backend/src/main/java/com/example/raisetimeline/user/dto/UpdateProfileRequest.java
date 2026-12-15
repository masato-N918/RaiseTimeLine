package com.example.raisetimeline.user.dto;

import com.example.raisetimeline.common.validation.MaxCodePoints;
import com.example.raisetimeline.post.PostContentPolicy;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * PATCH /api/v1/users/me のリクエスト（F09 4章）。username・email は変更できない。
 *
 * <p>表示名は登録時（F01）と同じルール。自己紹介は省略すると空にする。改行は使えるが、投稿本文と同じく前後の空白を除き、3 つ以上続く改行は 2 つにまとめる。
 */
public record UpdateProfileRequest(
    @NotNull(message = DISPLAY_NAME_MESSAGE)
        @Size(min = 1, max = 50, message = DISPLAY_NAME_MESSAGE)
        String displayName,
    @MaxCodePoints(value = BIO_MAX_LENGTH, message = BIO_MESSAGE) String bio) {

  public static final int BIO_MAX_LENGTH = 160;
  static final String DISPLAY_NAME_MESSAGE = "表示名は1〜50文字で入力してください";
  static final String BIO_MESSAGE = "自己紹介は160文字以内で入力してください";

  public UpdateProfileRequest {
    displayName = displayName == null ? null : displayName.strip();
    bio = PostContentPolicy.normalize(bio);
  }
}
