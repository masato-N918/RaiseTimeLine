package com.example.raisetimeline.auth.validation;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** パスワードのルール（F01 4章）。実物の Bean Validation で、メッセージまで確かめる。 */
class ValidPasswordValidatorTest {

  record Form(@ValidPassword String password) {}

  static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  static final Validator VALIDATOR = FACTORY.getValidator();

  static final String RULE_MESSAGE = "パスワードは8文字以上で、英字と数字を含めてください";

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @ParameterizedTest
  @ValueSource(strings = {"passw0rd", "A1234567", "1234567a", "パスワードpass1"})
  void acceptsEightOrMoreCharactersWithLetterAndDigit(String password) {
    assertThat(validate(password)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "passw0r", // 7 文字
        "password", // 数字がない
        "12345678", // 英字がない
        "１２３４ａｂｃｄ", // 全角の英数字は英字・数字として数えない
      })
  void rejectsPasswordBreakingRule(String password) {
    assertThat(validate(password)).containsExactly(RULE_MESSAGE);
  }

  /** BCrypt は 72 バイトまでしか使わないので、UTF-8 で 72 バイトを超えたら専用のメッセージで断る。 */
  @Test
  void rejectsMoreThan72BytesWithDedicatedMessage() {
    String ascii72 = "a1" + "x".repeat(70);
    assertThat(validate(ascii72)).isEmpty();
    assertThat(validate(ascii72 + "x")).containsExactly(ValidPasswordValidator.TOO_LONG_MESSAGE);

    // 全角は 1 文字 3 バイト。24 文字＋英数字 2 文字＝74 バイト
    assertThat(validate("a1" + "あ".repeat(24)))
        .containsExactly(ValidPasswordValidator.TOO_LONG_MESSAGE);
  }

  @Test
  void nullIsLeftToNotBlank() {
    assertThat(validate(null)).isEmpty();
  }

  private static Set<String> validate(String password) {
    return VALIDATOR.validate(new Form(password)).stream()
        .map(ConstraintViolation::getMessage)
        .collect(Collectors.toSet());
  }
}
