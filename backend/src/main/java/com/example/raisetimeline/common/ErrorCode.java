package com.example.raisetimeline.common;

import org.springframework.http.HttpStatus;

/** API のエラーコード（docs/05_api.md）。 */
public enum ErrorCode {
  VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "入力内容に誤りがあります"),
  CANNOT_FOLLOW_SELF(HttpStatus.BAD_REQUEST, "自分自身はフォローできません"),
  TOO_MANY_IMAGES(HttpStatus.BAD_REQUEST, "画像は4枚まで添付できます"),
  UNSUPPORTED_IMAGE_TYPE(HttpStatus.BAD_REQUEST, "対応していない画像形式です"),
  INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "メールアドレスまたはパスワードが違います"),
  UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "ログインしてください"),
  FORBIDDEN(HttpStatus.FORBIDDEN, "この操作は許可されていません"),
  NOT_FOUND(HttpStatus.NOT_FOUND, "指定されたリソースが見つかりません"),
  USER_NOT_FOUND(HttpStatus.NOT_FOUND, "このユーザは存在しません"),
  POST_NOT_FOUND(HttpStatus.NOT_FOUND, "この投稿は存在しないか、削除されました"),
  COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "このコメントは存在しないか、削除されました"),
  USERNAME_TAKEN(HttpStatus.CONFLICT, "このユーザIDはすでに使われています"),
  EMAIL_TAKEN(HttpStatus.CONFLICT, "このメールアドレスはすでに登録されています"),
  IMAGE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "画像が大きすぎます"),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "サーバでエラーが発生しました"),
  STORAGE_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "画像のアップロードに失敗しました。もう一度お試しください");

  private final HttpStatus status;
  private final String defaultMessage;

  ErrorCode(HttpStatus status, String defaultMessage) {
    this.status = status;
    this.defaultMessage = defaultMessage;
  }

  public HttpStatus status() {
    return status;
  }

  public String defaultMessage() {
    return defaultMessage;
  }
}
