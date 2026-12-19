package com.example.raisetimeline.common.logging;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.boot.json.JsonWriter.Members;
import org.springframework.boot.json.JsonWriter.ValueProcessor;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;

/**
 * 構造化ログ（ECS）の {@code @timestamp} を、+09:00 付きの日本時間にする（docs/09_logging.md 3章）。
 *
 * <p>ECS の既定は UTC（末尾が Z）。オフセットを付けるのでツールに読み込んでも時刻を取り違えない。 ゾーンはここで指定するので、サーバやコンテナのタイムゾーン設定には左右されない。
 * application.yml の {@code logging.structured.json.customizer} で登録する。
 */
public class JstTimestampCustomizer implements StructuredLoggingJsonMembersCustomizer<Object> {

  static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");

  /** 例：2026-12-19T10:00:00.123+09:00（ミリ秒まで、桁数を固定する）。 */
  static final DateTimeFormatter FORMATTER =
      DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSXXX").withZone(ZONE);

  @Override
  public void customize(Members<Object> members) {
    members.applyingValueProcessor(
        ValueProcessor.<Object>of(Instant.class, value -> format((Instant) value))
            .whenHasPath("@timestamp"));
  }

  static String format(Instant instant) {
    return FORMATTER.format(instant);
  }
}
