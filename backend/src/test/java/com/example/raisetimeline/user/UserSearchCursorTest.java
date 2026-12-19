package com.example.raisetimeline.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** ユーザ検索のカーソル（F12 5章）。 */
class UserSearchCursorTest {

  @Test
  void usernameContainingUnderscoreRoundTrips() {
    UserSearchCursor cursor = new UserSearchCursor(2, "taro_dev_2");

    assertThat(UserSearchCursor.decode(cursor.encode())).isEqualTo(cursor);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 2})
  void acceptsEveryRank(int rank) {
    assertThat(UserSearchCursor.decode(base64(rank + "_taro")).rank()).isEqualTo(rank);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "taro", // 区切りの _ がない
        "3_taro", // 順位が 0〜2 の外
        "-1_taro", "x_taro", // 順位が数値でない
        "1_", // username が空
      })
  void rejectsMalformedCursor(String raw) {
    assertInvalid(base64(raw));
  }

  @Test
  void rejectsNonBase64() {
    assertInvalid("%%%");
  }

  private static void assertInvalid(String cursor) {
    assertThatThrownBy(() -> UserSearchCursor.decode(cursor))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> {
              assertThat(ex.errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
              assertThat(ex.details())
                  .singleElement()
                  .satisfies(d -> assertThat(d.field()).isEqualTo("cursor"));
            });
  }

  private static String base64(String raw) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }
}
