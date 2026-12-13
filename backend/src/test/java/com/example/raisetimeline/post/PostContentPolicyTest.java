package com.example.raisetimeline.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import org.junit.jupiter.api.Test;

/** 投稿本文のルール（F03 4・5章）。 */
class PostContentPolicyTest {

  @Test
  void accepts280Characters() {
    String content = "あ".repeat(280);
    assertThat(PostContentPolicy.normalizeAndValidate(content, false)).isEqualTo(content);
  }

  @Test
  void rejects281Characters() {
    assertThatThrownBy(() -> PostContentPolicy.normalizeAndValidate("あ".repeat(281), false))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> {
              assertThat(ex.errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
              assertThat(ex.details())
                  .singleElement()
                  .satisfies(d -> {
                    assertThat(d.field()).isEqualTo("content");
                    assertThat(d.message()).isEqualTo("280文字以内で入力してください");
                  });
            });
  }

  @Test
  void countsEmojiAsOneCharacter() {
    // 😀 は UTF-16 では 2 単位だが、コードポイントでは 1 文字
    String content = "😀".repeat(280);
    assertThat(PostContentPolicy.normalizeAndValidate(content, false)).isEqualTo(content);
    assertThatThrownBy(() -> PostContentPolicy.normalizeAndValidate(content + "😀", false))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void stripsSurroundingWhitespaceBeforeCounting() {
    String content = "  \n" + "あ".repeat(280) + "\n  ";
    assertThat(PostContentPolicy.normalizeAndValidate(content, false)).isEqualTo("あ".repeat(280));
  }

  @Test
  void rejectsBlankContentWithoutImages() {
    assertThatThrownBy(() -> PostContentPolicy.normalizeAndValidate(" \n\t ", false))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> assertThat(ex.details().getFirst().message()).isEqualTo("本文か画像を入力してください"));
    assertThatThrownBy(() -> PostContentPolicy.normalizeAndValidate(null, false))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void allowsEmptyContentWithImages() {
    assertThat(PostContentPolicy.normalizeAndValidate("", true)).isEmpty();
  }

  @Test
  void collapsesThreeOrMoreNewlinesIntoTwo() {
    assertThat(PostContentPolicy.normalizeAndValidate("a\r\n\r\n\r\n\r\nb\n\nc\n\n\nd", false))
        .isEqualTo("a\n\nb\n\nc\n\nd");
  }

  @Test
  void keepsHtmlAsIs() {
    // エスケープは表示時に行う（NFR-04）。保存時はそのまま
    assertThat(PostContentPolicy.normalizeAndValidate("<script>alert(1)</script>", false))
        .isEqualTo("<script>alert(1)</script>");
  }
}
