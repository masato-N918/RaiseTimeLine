package com.example.raisetimeline.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

/** POST /api/v1/auth/login のリクエスト（F02 4章）。 */
public record LoginRequest(
    @NotBlank(message = "メールアドレスを入力してください") @Email(message = "メールアドレスの形式が正しくありません") String email,
    @NotEmpty(message = "パスワードを入力してください") String password) {

  public LoginRequest {
    email = email == null ? null : email.strip();
  }
}
