package com.example.raisetimeline.common;

import java.util.List;

/** 共通のエラーレスポンス（docs/05_api.md）。 */
public record ErrorResponse(String code, String message, List<FieldErrorDetail> details) {

  public record FieldErrorDetail(String field, String message) {}

  public static ErrorResponse of(ErrorCode code) {
    return new ErrorResponse(code.name(), code.defaultMessage(), List.of());
  }

  public static ErrorResponse of(ErrorCode code, List<FieldErrorDetail> details) {
    return new ErrorResponse(code.name(), code.defaultMessage(), details);
  }
}
