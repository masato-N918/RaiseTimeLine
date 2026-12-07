package com.example.raisetimeline.common;

/** エラーコードを持つ業務例外。GlobalExceptionHandler が共通のエラーレスポンスに変換する。 */
public class ApiException extends RuntimeException {

  private final ErrorCode errorCode;

  public ApiException(ErrorCode errorCode) {
    super(errorCode.defaultMessage());
    this.errorCode = errorCode;
  }

  public ErrorCode errorCode() {
    return errorCode;
  }
}
