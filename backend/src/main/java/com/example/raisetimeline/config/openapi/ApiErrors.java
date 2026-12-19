package com.example.raisetimeline.config.openapi;

import com.example.raisetimeline.common.ErrorCode;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * API 仕様書（OpenAPI）に載せる、その API 固有のエラー。
 *
 * <p>HTTP ステータス・説明・例は {@link ErrorCode} から組み立てる（{@link OpenApiConfig}）。全 API 共通の
 * VALIDATION_ERROR・UNAUTHORIZED・INTERNAL_ERROR は書かなくてよい。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface ApiErrors {

  ErrorCode[] value();
}
