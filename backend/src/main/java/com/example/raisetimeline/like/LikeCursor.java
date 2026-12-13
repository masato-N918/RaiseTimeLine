package com.example.raisetimeline.like;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;

/**
 * いいねしたユーザ一覧のカーソル。「いいねした日時＋ユーザ id」を Base64URL にした文字列（docs/05_api.md 1.3）。
 *
 * <p>日時だけだと同じ日時のいいねを取りこぼす・重複するので、ユーザ id を組み合わせて並び順を一意にする。
 */
record LikeCursor(Instant createdAt, long userId) {

  private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
  private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

  static LikeCursor of(Like like) {
    return new LikeCursor(like.getCreatedAt(), like.getId().userId());
  }

  String encode() {
    return ENCODER.encodeToString((createdAt + "_" + userId).getBytes(StandardCharsets.UTF_8));
  }

  /** 前回の nextCursor を読み戻す。形式が正しくなければ 400 VALIDATION_ERROR。 */
  static LikeCursor decode(String cursor) {
    try {
      String raw = new String(DECODER.decode(cursor), StandardCharsets.UTF_8);
      int sep = raw.lastIndexOf('_');
      if (sep < 0) {
        throw invalid();
      }
      return new LikeCursor(
          Instant.parse(raw.substring(0, sep)), Long.parseLong(raw.substring(sep + 1)));
    } catch (IllegalArgumentException | DateTimeParseException e) {
      // NumberFormatException も IllegalArgumentException の一種
      throw invalid();
    }
  }

  private static ApiException invalid() {
    return new ApiException(
        ErrorCode.VALIDATION_ERROR, List.of(new FieldErrorDetail("cursor", "cursor が正しくありません")));
  }
}
