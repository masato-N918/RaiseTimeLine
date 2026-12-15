package com.example.raisetimeline.common;

import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;

/**
 * 「日時＋id」を Base64URL にしたカーソル（docs/05_api.md 1.3）。いいねしたユーザ一覧・フォロー中一覧・フォロワー一覧で使う。
 *
 * <p>日時だけだと同じ日時の行を取りこぼす・重複するので、id を組み合わせて並び順を一意にする。
 */
public record CreatedAtIdCursor(Instant createdAt, long id) {

  private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
  private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

  public String encode() {
    return ENCODER.encodeToString((createdAt + "_" + id).getBytes(StandardCharsets.UTF_8));
  }

  /** 前回の nextCursor を読み戻す。形式が正しくなければ 400 VALIDATION_ERROR。 */
  public static CreatedAtIdCursor decode(String cursor) {
    try {
      String raw = new String(DECODER.decode(cursor), StandardCharsets.UTF_8);
      int sep = raw.lastIndexOf('_');
      if (sep < 0) {
        throw invalid();
      }
      return new CreatedAtIdCursor(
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
