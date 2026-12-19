package com.example.raisetimeline.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class JstTimestampCustomizerTest {

  @Test
  void formatsAsJapanTimeWithOffset() {
    Instant instant = Instant.parse("2026-12-19T01:00:00.123Z");

    String formatted = JstTimestampCustomizer.format(instant);

    assertThat(formatted).isEqualTo("2026-12-19T10:00:00.123+09:00");
    // UTC で表した時刻と同じ瞬間を指す
    assertThat(OffsetDateTime.parse(formatted).toInstant()).isEqualTo(instant);
  }

  @Test
  void keepsMillisecondDigitsFixed() {
    assertThat(JstTimestampCustomizer.format(Instant.parse("2026-12-19T15:00:00Z")))
        .isEqualTo("2026-12-20T00:00:00.000+09:00");
  }
}
