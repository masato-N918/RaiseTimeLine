package com.example.raisetimeline.auth.dto;

import com.example.raisetimeline.auth.validation.NotReservedUsername;
import com.example.raisetimeline.auth.validation.ValidPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** POST /api/v1/auth/register のリクエスト（F01 4章）。passwordConfirm はフロントだけで確認する。 */
public record RegisterRequest(
    @NotNull(message = USERNAME_MESSAGE)
        @Pattern(regexp = "^[A-Za-z0-9_]{3,15}$", message = USERNAME_MESSAGE)
        @NotReservedUsername
        @Schema(description = "ユーザID。3〜15 文字の半角英数字と _。me などの予約語は使えない", example = "hanako")
        String username,
    @NotNull(message = DISPLAY_NAME_MESSAGE)
        @Size(min = 1, max = 50, message = DISPLAY_NAME_MESSAGE)
        String displayName,
    @NotBlank(message = EMAIL_MESSAGE)
        @Email(message = EMAIL_MESSAGE)
        @Size(max = 255, message = "メールアドレスは255文字以内で入力してください")
        String email,
    @NotNull(message = PASSWORD_MESSAGE)
        @ValidPassword
        @Schema(description = "8 文字以上で、英字と数字を両方含める", format = "password")
        String password) {

  static final String USERNAME_MESSAGE = "ユーザIDは3〜15文字の半角英数字と_で入力してください";
  static final String DISPLAY_NAME_MESSAGE = "表示名は1〜50文字で入力してください";
  static final String EMAIL_MESSAGE = "メールアドレスの形式が正しくありません";
  static final String PASSWORD_MESSAGE = "パスワードは8文字以上で、英字と数字を含めてください";

  /** 表示名とメールアドレスの前後の空白は取り除いてからチェックする。 */
  public RegisterRequest {
    displayName = displayName == null ? null : displayName.strip();
    email = email == null ? null : email.strip();
  }
}
