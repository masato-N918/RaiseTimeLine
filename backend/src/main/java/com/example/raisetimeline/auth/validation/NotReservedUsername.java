package com.example.raisetimeline.auth.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 予約語（画面や API のパスと重なる語）を username に使わせない（F01 5章）。大文字小文字は区別しない。 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NotReservedUsernameValidator.class)
public @interface NotReservedUsername {

  String message() default "このユーザIDは使用できません";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
