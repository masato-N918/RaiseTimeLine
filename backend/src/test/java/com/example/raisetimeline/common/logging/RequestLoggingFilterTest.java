package com.example.raisetimeline.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class RequestLoggingFilterTest {

  private static final String UUID_PATTERN =
      "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

  @ParameterizedTest
  @ValueSource(strings = {"abc-123_XYZ", "4f1c2b7e-1d2a-4c3b-9e8f-0a1b2c3d4e5f", "a"})
  void keepsValidRequestId(String header) {
    assertThat(RequestLoggingFilter.resolveRequestId(header)).isEqualTo(header);
  }

  @Test
  void keepsRequestIdOf64Characters() {
    String header = "a".repeat(64);
    assertThat(RequestLoggingFilter.resolveRequestId(header)).isEqualTo(header);
  }

  /** 改行などでにせのログ行を作られないよう、形の合わない値は使わずに作り直す。 */
  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"abc\ndef", "abc def", "<script>", "abc\"}"})
  void generatesNewIdForInvalidHeader(String header) {
    assertThat(RequestLoggingFilter.resolveRequestId(header)).matches(UUID_PATTERN);
  }

  @Test
  void generatesNewIdForTooLongHeader() {
    assertThat(RequestLoggingFilter.resolveRequestId("a".repeat(65))).matches(UUID_PATTERN);
  }
}
