package com.example.raisetimeline.common;

import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 例外を共通のエラーレスポンス（docs/05_api.md）に変換する。 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
    return toResponse(ex.errorCode(), ex.details());
  }

  /** Bean Validation のエラーを項目ごとのメッセージにする（NFR-42）。 */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
    List<FieldErrorDetail> details =
        ex.getBindingResult().getFieldErrors().stream()
            .map(e -> new FieldErrorDetail(e.getField(), e.getDefaultMessage()))
            .toList();
    return toResponse(ErrorCode.VALIDATION_ERROR, details);
  }

  /** JSON の形が壊れているなど、リクエスト本文を読めないとき。 */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ErrorResponse> handleNotReadable(HttpMessageNotReadableException ex) {
    return toResponse(ErrorCode.VALIDATION_ERROR, List.of());
  }

  /** パス・クエリの型が合わない（/posts/abc、limit=abc など）。 */
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
    return toResponse(
        ErrorCode.VALIDATION_ERROR, List.of(new FieldErrorDetail(ex.getName(), "値の形式が正しくありません")));
  }

  /** 必須のクエリパラメータがない。 */
  @ExceptionHandler(MissingServletRequestParameterException.class)
  ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException ex) {
    return toResponse(
        ErrorCode.VALIDATION_ERROR,
        List.of(new FieldErrorDetail(ex.getParameterName(), "指定してください")));
  }

  /** multipart の必須のファイル（avatar など）がない。 */
  @ExceptionHandler(MissingServletRequestPartException.class)
  ResponseEntity<ErrorResponse> handleMissingPart(MissingServletRequestPartException ex) {
    return toResponse(
        ErrorCode.VALIDATION_ERROR,
        List.of(new FieldErrorDetail(ex.getRequestPartName(), "ファイルを選んでください")));
  }

  /** アップロードが spring.servlet.multipart の上限を超えた。用途ごとの上限は ImageProcessor が確認する。 */
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  ResponseEntity<ErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
    return toResponse(ErrorCode.IMAGE_TOO_LARGE, List.of());
  }

  /** multipart として読めないリクエスト。 */
  @ExceptionHandler(MultipartException.class)
  ResponseEntity<ErrorResponse> handleMultipart(MultipartException ex) {
    return toResponse(ErrorCode.VALIDATION_ERROR, List.of());
  }

  /** パス・クエリの @Min・@Max などの違反（limit=100 など）。 */
  @ExceptionHandler(HandlerMethodValidationException.class)
  ResponseEntity<ErrorResponse> handleMethodValidation(HandlerMethodValidationException ex) {
    List<FieldErrorDetail> details =
        ex.getParameterValidationResults().stream()
            .flatMap(result ->
                result.getResolvableErrors().stream()
                    .map(error ->
                        new FieldErrorDetail(
                            result.getMethodParameter().getParameterName(),
                            error.getDefaultMessage())))
            .toList();
    return toResponse(ErrorCode.VALIDATION_ERROR, details);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<ErrorResponse> handleNotFound(NoResourceFoundException ex) {
    return toResponse(ErrorCode.NOT_FOUND, List.of());
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex) {
    return toResponse(ErrorCode.UNAUTHORIZED, List.of());
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
    return toResponse(ErrorCode.FORBIDDEN, List.of());
  }

  /** それ以外の例外。Spring MVC のクライアントエラー（405・415 など）はそのステータスのまま返す。 想定外の例外は詳細をログにだけ出し、レスポンスには含めない。 */
  @ExceptionHandler(Exception.class)
  ResponseEntity<ErrorResponse> handleOther(Exception ex) {
    if (ex instanceof org.springframework.web.ErrorResponse er
        && er.getStatusCode().is4xxClientError()) {
      HttpStatus status = HttpStatus.valueOf(er.getStatusCode().value());
      return ResponseEntity.status(status)
          .body(new ErrorResponse(status.name(), status.getReasonPhrase(), List.of()));
    }
    log.error("Unexpected error", ex);
    return toResponse(ErrorCode.INTERNAL_ERROR, List.of());
  }

  private static ResponseEntity<ErrorResponse> toResponse(
      ErrorCode code, List<FieldErrorDetail> details) {
    return ResponseEntity.status(code.status()).body(ErrorResponse.of(code, details));
  }
}
