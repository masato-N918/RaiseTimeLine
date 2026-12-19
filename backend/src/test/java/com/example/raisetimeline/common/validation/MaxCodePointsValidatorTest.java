package com.example.raisetimeline.common.validation;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/** 文字数の上限（絵文字 1 つ＝1 文字。F03・F09）。 */
class MaxCodePointsValidatorTest {

  record Form(@MaxCodePoints(value = 3, message = "3文字以内") String text) {}

  static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  static final Validator VALIDATOR = FACTORY.getValidator();

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @Test
  void countsSurrogatePairAsOneCharacter() {
    // "😀" は Java の String では長さ 2（サロゲートペア）
    assertThat("😀😀😀".length()).isEqualTo(6);
    assertThat(validate("😀😀😀")).isEmpty();
    assertThat(validate("😀😀😀a")).containsExactly("3文字以内");
  }

  @Test
  void acceptsEmptyAndNull() {
    assertThat(validate("")).isEmpty();
    assertThat(validate(null)).isEmpty();
  }

  private static List<String> validate(String text) {
    return VALIDATOR.validate(new Form(text)).stream()
        .map(ConstraintViolation::getMessage)
        .toList();
  }
}
