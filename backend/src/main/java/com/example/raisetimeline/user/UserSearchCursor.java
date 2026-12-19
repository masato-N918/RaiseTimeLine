package com.example.raisetimeline.user;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

/**
 * ユーザ検索のカーソル（docs/05_api.md 1.3、F12 5章）。検索結果は「順位（0〜2）→ username」の順に並ぶので、最後の行の順位と username を
 * Base64URL にする。username は一意なので、この 2 つで並び順が一意に決まる。
 */
public record UserSearchCursor(int rank, String username) {

  private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
  private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

  public String encode() {
    return ENCODER.encodeToString((rank + "_" + username).getBytes(StandardCharsets.UTF_8));
  }

  /** 前回の nextCursor を読み戻す。形式が正しくなければ 400 VALIDATION_ERROR。 */
  public static UserSearchCursor decode(String cursor) {
    try {
      String raw = new String(DECODER.decode(cursor), StandardCharsets.UTF_8);
      // username に "_" が含まれうるので、最初の "_" で分ける
      int sep = raw.indexOf('_');
      if (sep < 0) {
        throw invalid();
      }
      int rank = Integer.parseInt(raw.substring(0, sep));
      String username = raw.substring(sep + 1);
      if (rank < 0 || rank > 2 || username.isEmpty()) {
        throw invalid();
      }
      return new UserSearchCursor(rank, username);
    } catch (IllegalArgumentException e) {
      // NumberFormatException も IllegalArgumentException の一種
      throw invalid();
    }
  }

  private static ApiException invalid() {
    return new ApiException(
        ErrorCode.VALIDATION_ERROR, List.of(new FieldErrorDetail("cursor", "cursor が正しくありません")));
  }
}
