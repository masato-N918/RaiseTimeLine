package com.example.raisetimeline.auth.validation;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 予約語のユーザID（F01 5章）。 */
class NotReservedUsernameValidatorTest {

  record Form(@NotReservedUsername String username) {}

  static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  static final Validator VALIDATOR = FACTORY.getValidator();

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @ParameterizedTest
  @ValueSource(strings = {"admin", "Admin", "API", "settings", "users"})
  void rejectsReservedWordIgnoringCase(String username) {
    assertThat(validate(username)).containsExactly("このユーザIDは使用できません");
  }

  @ParameterizedTest
  @ValueSource(strings = {"admin1", "my_admin", "user", "taro"})
  void acceptsOtherNames(String username) {
    assertThat(validate(username)).isEmpty();
  }

  @Test
  void nullIsLeftToNotBlank() {
    assertThat(validate(null)).isEmpty();
  }

  private static List<String> validate(String username) {
    return VALIDATOR.validate(new Form(username)).stream()
        .map(ConstraintViolation::getMessage)
        .toList();
  }
}
