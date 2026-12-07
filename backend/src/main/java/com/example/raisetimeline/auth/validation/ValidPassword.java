package com.example.raisetimeline.auth.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * パスワードのルール（F01 4章）。8 文字以上、英字と数字をそれぞれ 1 文字以上含み、UTF-8 で 72 バイト以内（BCrypt の上限）。 null は対象外（@NotNull
 * と組み合わせる）。
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidPasswordValidator.class)
public @interface ValidPassword {

  String message() default "パスワードは8文字以上で、英字と数字を含めてください";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
