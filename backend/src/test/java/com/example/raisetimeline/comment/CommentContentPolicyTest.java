package com.example.raisetimeline.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** コメント本文のルール（F08 4章）。 */
class CommentContentPolicyTest {

  @Test
  void accepts280Characters() {
    String content = "あ".repeat(280);
    assertThat(CommentContentPolicy.normalizeAndValidate(content)).isEqualTo(content);
  }

  @Test
  void countsEmojiAsOneCharacter() {
    // 😀 は UTF-16 では 2 単位だが、1 文字として数える
    String content = "😀".repeat(280);
    assertThat(CommentContentPolicy.normalizeAndValidate(content)).isEqualTo(content);
  }

  @Test
  void stripsSurroundingWhitespace() {
    assertThat(CommentContentPolicy.normalizeAndValidate("  ありがとう\r\n")).isEqualTo("ありがとう");
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "   ", "\n\n"})
  void rejectsEmpty(String content) {
    assertInvalid(content);
  }

  @Test
  void rejects281Characters() {
    assertInvalid("あ".repeat(281));
  }

  private static void assertInvalid(String content) {
    assertThatThrownBy(() -> CommentContentPolicy.normalizeAndValidate(content))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> {
              assertThat(ex.errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
              assertThat(ex.details())
                  .singleElement()
                  .satisfies(d -> {
                    assertThat(d.field()).isEqualTo("content");
                    assertThat(d.message()).isEqualTo("コメントは1〜280文字で入力してください");
                  });
            });
  }
}
