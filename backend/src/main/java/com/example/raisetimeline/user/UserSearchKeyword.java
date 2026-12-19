package com.example.raisetimeline.user;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import java.util.List;
import java.util.Locale;

/**
 * ユーザ検索のキーワード（F12 4章・5章）。前後の空白と先頭の {@code @} を取り除き、小文字にそろえた値を持つ。
 *
 * @param value 正規化したキーワード（1〜50 コードポイント、小文字）
 */
public record UserSearchKeyword(String value) {

  static final int MAX_LENGTH = 50;
  static final String MESSAGE = "検索キーワードを50文字以内で入力してください";

  /** 送られた q を正規化する。空・長すぎる場合は 400 VALIDATION_ERROR。 */
  public static UserSearchKeyword parse(String q) {
    String s = q == null ? "" : q.strip();
    if (s.startsWith("@")) {
      s = s.substring(1).strip();
    }
    if (s.isEmpty() || s.codePointCount(0, s.length()) > MAX_LENGTH) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, List.of(new FieldErrorDetail("q", MESSAGE)));
    }
    return new UserSearchKeyword(s.toLowerCase(Locale.ROOT));
  }

  /**
   * LIKE に埋め込む形。{@code \ % _} をワイルドカードとして扱わないよう {@code \} でエスケープする（SQL 側で {@code ESCAPE '\'}）。前後の
   * {@code %} は SQL 側で付ける。
   */
  public String likeEscaped() {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  /**
   * 並び順の順位（F12 5章）。0: username の完全一致、1: 前方一致、2: その他の部分一致。
   *
   * <p>SQL の CASE 式と同じ規則で、カーソルを作るときに使う。
   */
  public int rankOf(String username) {
    if (username.equals(value)) {
      return 0;
    }
    return username.startsWith(value) ? 1 : 2;
  }
}
