package com.example.raisetimeline.auth.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;

public class ValidPasswordValidator implements ConstraintValidator<ValidPassword, String> {

  static final int MIN_LENGTH = 8;

  /** BCrypt は 72 バイトを超えた部分を無視するため、それ以上は受け付けない。 */
  static final int MAX_BYTES = 72;

  static final String TOO_LONG_MESSAGE = "パスワードは72バイト（半角72文字）以内で入力してください";

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    if (value == null) {
      return true;
    }
    if (value.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
      context.disableDefaultConstraintViolation();
      context.buildConstraintViolationWithTemplate(TOO_LONG_MESSAGE).addConstraintViolation();
      return false;
    }
    return value.length() >= MIN_LENGTH
        && value.chars().anyMatch(c -> (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z'))
        && value.chars().anyMatch(c -> c >= '0' && c <= '9');
  }
}
