package com.example.raisetimeline.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 「日時＋id」のカーソル（docs/05_api.md 1.3）。 */
class CreatedAtIdCursorTest {

  @Test
  void encodedCursorDecodesToSameValue() {
    CreatedAtIdCursor cursor =
        new CreatedAtIdCursor(Instant.parse("2026-12-19T03:04:05.123456Z"), 42);

    String encoded = cursor.encode();

    // URL のクエリにそのまま載せられる（パディングなしの Base64URL）
    assertThat(encoded).doesNotContain("=", "+", "/");
    assertThat(CreatedAtIdCursor.decode(encoded)).isEqualTo(cursor);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "2026-12-19T03:04:05Z", // 区切りの _ がない
        "not-a-date_1", // 日時が読めない
        "2026-12-19T03:04:05Z_abc", // id が数値でない
        "2026-12-19T03:04:05Z_", // id が空
      })
  void rejectsMalformedCursor(String raw) {
    assertInvalid(base64(raw));
  }

  @Test
  void rejectsNonBase64() {
    assertInvalid("%%%");
  }

  private static void assertInvalid(String cursor) {
    assertThatThrownBy(() -> CreatedAtIdCursor.decode(cursor))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> {
              assertThat(ex.errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
              assertThat(ex.details())
                  .singleElement()
                  .satisfies(d -> {
                    assertThat(d.field()).isEqualTo("cursor");
                    assertThat(d.message()).isEqualTo("cursor が正しくありません");
                  });
            });
  }

  private static String base64(String raw) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }
}
