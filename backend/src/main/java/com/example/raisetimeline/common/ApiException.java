package com.example.raisetimeline.common;

import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import java.util.List;

/** エラーコードを持つ業務例外。GlobalExceptionHandler が共通のエラーレスポンスに変換する。 */
public class ApiException extends RuntimeException {

  private final ErrorCode errorCode;
  private final List<FieldErrorDetail> details;

  public ApiException(ErrorCode errorCode) {
    this(errorCode, List.of());
  }

  /** 項目ごとのエラー内容（details）を付けて返すとき。Bean Validation で書けない業務ルールの入力チェックに使う。 */
  public ApiException(ErrorCode errorCode, List<FieldErrorDetail> details) {
    super(errorCode.defaultMessage());
    this.errorCode = errorCode;
    this.details = List.copyOf(details);
  }

  public ErrorCode errorCode() {
    return errorCode;
  }

  public List<FieldErrorDetail> details() {
    return details;
  }
}
