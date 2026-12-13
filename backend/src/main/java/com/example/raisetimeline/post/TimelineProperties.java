package com.example.raisetimeline.post;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * タイムラインの設定（app.timeline.*）。
 *
 * @param newCountTtl 新着件数に使う「最新の投稿 id」をメモリに持つ時間。結合テストでは 0 にして毎回 DB から読む
 */
@ConfigurationProperties("app.timeline")
public record TimelineProperties(Duration newCountTtl) {

  public TimelineProperties {
    newCountTtl = newCountTtl == null ? Duration.ofSeconds(5) : newCountTtl;
  }
}
