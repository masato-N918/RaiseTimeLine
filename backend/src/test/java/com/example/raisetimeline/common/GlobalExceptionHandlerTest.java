package com.example.raisetimeline.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 例外から共通のエラーレスポンス（docs/05_api.md 1.4）への変換。
 *
 * <p>入力エラー・401・403・404 などは各 API テストで通しで確かめている。ここでは API
 * テストで起こしにくい例外（アップロード上限の超過・想定外の例外）を、ハンドラを直接呼んで確かめる。
 */
class GlobalExceptionHandlerTest {

  final GlobalExceptionHandler handler = new GlobalExceptionHandler();

  @Test
  void uploadOverServletLimitIsImageTooLarge() {
    assertError(
        handler.handleMaxUploadSize(new MaxUploadSizeExceededException(10)),
        HttpStatus.CONTENT_TOO_LARGE,
        ErrorCode.IMAGE_TOO_LARGE);
  }

  @Test
  void unreadableMultipartIsValidationError() {
    assertError(
        handler.handleMultipart(new MultipartException("broken")),
        HttpStatus.BAD_REQUEST,
        ErrorCode.VALIDATION_ERROR);
  }

  @Test
  void securityExceptionsBecome401And403() {
    assertError(
        handler.handleAuthentication(new BadCredentialsException("bad")),
        HttpStatus.UNAUTHORIZED,
        ErrorCode.UNAUTHORIZED);
    assertError(
        handler.handleAccessDenied(new AccessDeniedException("denied")),
        HttpStatus.FORBIDDEN,
        ErrorCode.FORBIDDEN);
  }

  @Test
  void unknownPathIsNotFound() {
    assertError(
        handler.handleNotFound(mock(NoResourceFoundException.class)),
        HttpStatus.NOT_FOUND,
        ErrorCode.NOT_FOUND);
  }

  /** Spring MVC のクライアントエラー（405 など）は、そのステータスのまま返す。 */
  @Test
  void springClientErrorKeepsItsStatus() {
    ResponseEntity<ErrorResponse> response =
        handler.handleOther(
            new HttpRequestMethodNotSupportedException(
                HttpMethod.PATCH.name(), Set.of(HttpMethod.GET.name())));

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    assertThat(response.getBody())
        .isEqualTo(new ErrorResponse("METHOD_NOT_ALLOWED", "Method Not Allowed", List.of()));
  }

  /** 想定外の例外は 500。例外のメッセージ（内部の情報）はレスポンスに出さない。 */
  @Test
  void unexpectedExceptionIsInternalErrorWithoutDetails() {
    ResponseEntity<ErrorResponse> response =
        handler.handleOther(new IllegalStateException("SELECT * FROM users でエラー"));

    assertError(response, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR);
    assertThat(response.getBody().message()).isEqualTo("サーバでエラーが発生しました").doesNotContain("SELECT");
  }

  private static void assertError(
      ResponseEntity<ErrorResponse> response, HttpStatus status, ErrorCode code) {
    assertThat(response.getStatusCode()).isEqualTo(status);
    assertThat(response.getBody()).isEqualTo(ErrorResponse.of(code, List.of()));
  }
}
