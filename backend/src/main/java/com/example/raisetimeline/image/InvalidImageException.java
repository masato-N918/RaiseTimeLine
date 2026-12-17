package com.example.raisetimeline.image;

/** 画像として読めない（形式は合っているが中身が壊れている など）。呼び出し元で UNSUPPORTED_IMAGE_TYPE にする。 */
class InvalidImageException extends RuntimeException {

  InvalidImageException(String message) {
    super(message);
  }

  InvalidImageException(String message, Throwable cause) {
    super(message, cause);
  }
}
