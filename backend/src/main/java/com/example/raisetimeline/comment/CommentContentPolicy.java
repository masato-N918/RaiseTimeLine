package com.example.raisetimeline.comment;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import com.example.raisetimeline.post.PostContentPolicy;
import java.util.List;

/**
 * コメント本文のルール（F08 4章）。正規化は投稿と同じ（{@link PostContentPolicy#normalize}）。
 *
 * <p>前後の空白を除いたうえで、Unicode のコードポイント単位で 1〜280 文字。
 */
public final class CommentContentPolicy {

  public static final int MAX_LENGTH = 280;

  static final String MESSAGE = "コメントは1〜280文字で入力してください";

  private CommentContentPolicy() {}

  /** 本文を正規化し、ルールに合わなければ VALIDATION_ERROR を投げる。 */
  public static String normalizeAndValidate(String raw) {
    String content = PostContentPolicy.normalize(raw);
    int length = content.codePointCount(0, content.length());
    if (length == 0 || length > MAX_LENGTH) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, List.of(new FieldErrorDetail("content", MESSAGE)));
    }
    return content;
  }
}
