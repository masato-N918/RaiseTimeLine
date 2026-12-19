package com.example.raisetimeline.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** ユーザ検索のキーワード（F12 4章・5章）。 */
class UserSearchKeywordTest {

  @Test
  void stripsWhitespaceAndLeadingAtAndLowercases() {
    assertThat(UserSearchKeyword.parse("  @Taro_Dev  ").value()).isEqualTo("taro_dev");
    // @ の後ろの空白も除く
    assertThat(UserSearchKeyword.parse("@ Taro").value()).isEqualTo("taro");
    // 先頭以外の @ は残す
    assertThat(UserSearchKeyword.parse("a@b").value()).isEqualTo("a@b");
  }

  @Test
  void countsEmojiAsOneCharacter() {
    String fifty = "😀".repeat(50);
    assertThat(UserSearchKeyword.parse(fifty).value()).isEqualTo(fifty);
    assertInvalid(fifty + "a");
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "   ", "@", " @ "})
  void rejectsEmptyKeyword(String q) {
    assertInvalid(q);
  }

  @Test
  void escapesLikeWildcards() {
    assertThat(UserSearchKeyword.parse("a%b_c\\d").likeEscaped()).isEqualTo("a\\%b\\_c\\\\d");
    assertThat(UserSearchKeyword.parse("taro").likeEscaped()).isEqualTo("taro");
  }

  @Test
  void ranksExactThenPrefixThenOthers() {
    UserSearchKeyword keyword = UserSearchKeyword.parse("taro");

    assertThat(keyword.rankOf("taro")).isZero();
    assertThat(keyword.rankOf("taro_dev")).isEqualTo(1);
    assertThat(keyword.rankOf("hanako_taro")).isEqualTo(2);
  }

  private static void assertInvalid(String q) {
    assertThatThrownBy(() -> UserSearchKeyword.parse(q))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> {
              assertThat(ex.errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
              assertThat(ex.details())
                  .singleElement()
                  .satisfies(d -> {
                    assertThat(d.field()).isEqualTo("q");
                    assertThat(d.message()).isEqualTo(UserSearchKeyword.MESSAGE);
                  });
            });
  }
}
