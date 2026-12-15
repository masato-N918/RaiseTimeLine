package com.example.raisetimeline.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 文字数の上限を Unicode のコードポイント単位で確かめる（絵文字 1 つ＝1 文字。フロントの {@code [...text].length} と同じ数え方）。
 *
 * <p>{@code @Size} は UTF-16 の単位で数えるため、絵文字が 2 文字と数えられてしまう。null は対象外。
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = MaxCodePointsValidator.class)
public @interface MaxCodePoints {

  int value();

  String message();

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
