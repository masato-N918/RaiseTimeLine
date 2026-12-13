package com.example.raisetimeline.post;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 投稿本文のルール（F03 4・5章、F05 4章）。
 *
 * <ul>
 *   <li>改行コードを LF にそろえ、前後の空白・改行を取り除く
 *   <li>3 つ以上続く改行は 2 つにまとめる（空行の連打を防ぐ）
 *   <li>文字数は Unicode のコードポイント単位で数え、280 文字まで（フロントと同じ数え方）
 *   <li>本文と画像のどちらか一方は必須
 * </ul>
 */
public final class PostContentPolicy {

  public static final int MAX_LENGTH = 280;

  static final String TOO_LONG_MESSAGE = "280文字以内で入力してください";
  static final String EMPTY_MESSAGE = "本文か画像を入力してください";

  private static final Pattern EXCESS_NEWLINES = Pattern.compile("\n{3,}");

  private PostContentPolicy() {}

  /** 本文を正規化し、ルールに合わなければ VALIDATION_ERROR を投げる。 */
  public static String normalizeAndValidate(String raw, boolean hasImages) {
    String content = normalize(raw);
    int length = content.codePointCount(0, content.length());
    if (length > MAX_LENGTH) {
      throw invalid(TOO_LONG_MESSAGE);
    }
    if (length == 0 && !hasImages) {
      throw invalid(EMPTY_MESSAGE);
    }
    return content;
  }

  /** 改行コードを LF にそろえ、前後の空白を除き、3 つ以上続く改行を 2 つにまとめる（コメントでも使う）。 */
  public static String normalize(String raw) {
    if (raw == null) {
      return "";
    }
    String content = raw.replace("\r\n", "\n").replace('\r', '\n').strip();
    return EXCESS_NEWLINES.matcher(content).replaceAll("\n\n");
  }

  private static ApiException invalid(String message) {
    return new ApiException(
        ErrorCode.VALIDATION_ERROR, List.of(new FieldErrorDetail("content", message)));
  }
}
