package com.example.raisetimeline.auth.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Locale;
import java.util.Set;

public class NotReservedUsernameValidator
    implements ConstraintValidator<NotReservedUsername, String> {

  /** 予約語の一覧。F01 の 5 章と合わせて管理する。 */
  static final Set<String> RESERVED =
      Set.of(
          "admin",
          "administrator",
          "api",
          "auth",
          "explore",
          "help",
          "home",
          "login",
          "logout",
          "me",
          "notifications",
          "posts",
          "register",
          "root",
          "search",
          "settings",
          "signup",
          "support",
          "system",
          "timeline",
          "users");

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    return value == null || !RESERVED.contains(value.toLowerCase(Locale.ROOT));
  }
}
