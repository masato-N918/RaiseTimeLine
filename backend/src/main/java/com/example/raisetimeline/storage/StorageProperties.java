package com.example.raisetimeline.storage;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 画像の保存先（app.storage.*、docs/06_tech_stack.md 5章）。
 *
 * <p>ローカルは S3 互換ストレージ（endpoint と accessKey・secretKey を指定）、本番は Amazon S3（endpoint を空にし、キーも指定せず EC2 の
 * IAM ロールで認証する）。publicBaseUrl は画像 URL の先頭（ローカルは ストレージのバケット URL、本番は CloudFront のドメイン）。
 *
 * @param endpoint S3 互換ストレージの URL。空なら Amazon S3
 * @param region リージョン
 * @param bucket 画像バケット名
 * @param publicBaseUrl 画像 URL の先頭（末尾の / は不要）
 * @param accessKey アクセスキー。空なら既定の認証（IAM ロールなど）を使う
 * @param secretKey シークレットキー
 * @param pathStyle パス形式（http://host/bucket/key）でアクセスするか。S3 互換ストレージでは true
 */
@ConfigurationProperties("app.storage")
public record StorageProperties(
    URI endpoint,
    String region,
    String bucket,
    String publicBaseUrl,
    String accessKey,
    String secretKey,
    boolean pathStyle) {

  public StorageProperties {
    if (bucket == null || bucket.isBlank()) {
      throw new IllegalArgumentException("app.storage.bucket を設定してください");
    }
    if (publicBaseUrl == null || publicBaseUrl.isBlank()) {
      throw new IllegalArgumentException("app.storage.public-base-url を設定してください");
    }
    publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
  }

  boolean hasStaticCredentials() {
    return accessKey != null && !accessKey.isBlank();
  }
}
