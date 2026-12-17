package com.example.raisetimeline.storage;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 画像の保存先（app.storage.*、docs/06_tech_stack.md 6章）。
 *
 * <p>バケットは公開しない（NFR-09）。画像の URL は次のどちらかで作る。
 *
 * <ul>
 *   <li>publicBaseUrl を指定したとき：その URL ＋キー（本番の CloudFront。OAC で S3 を非公開のまま配信する）
 *   <li>指定しないとき：期限付きの署名付き URL（ローカル開発。開発用バケットを直接読む）
 * </ul>
 *
 * <p>認証は accessKey・secretKey を指定すればそのキー、指定しなければ AWS SDK の既定の方法（ローカルは AWS CLI の設定、本番は EC2 の IAM
 * ロール）を使う。endpoint・pathStyle は S3 互換ストレージ（テストの SeaweedFS）向け。
 *
 * @param endpoint S3 互換ストレージの URL。空なら Amazon S3
 * @param region リージョン
 * @param bucket 画像バケット名
 * @param publicBaseUrl 画像 URL の先頭（末尾の / は不要）。空なら署名付き URL を使う
 * @param presignedUrlTtl 署名付き URL の有効期間
 * @param accessKey アクセスキー。空なら既定の認証を使う
 * @param secretKey シークレットキー
 * @param pathStyle パス形式（http://host/bucket/key）でアクセスするか。S3 互換ストレージでは true
 */
@ConfigurationProperties("app.storage")
public record StorageProperties(
    URI endpoint,
    String region,
    String bucket,
    String publicBaseUrl,
    Duration presignedUrlTtl,
    String accessKey,
    String secretKey,
    boolean pathStyle) {

  /** 署名付き URL の有効期間の既定値。開いたままの画面でも画像が切れにくいよう長めにする（上限は 7 日）。 */
  static final Duration DEFAULT_PRESIGNED_URL_TTL = Duration.ofHours(12);

  public StorageProperties {
    if (bucket == null || bucket.isBlank()) {
      throw new IllegalArgumentException("app.storage.bucket を設定してください");
    }
    publicBaseUrl =
        publicBaseUrl == null || publicBaseUrl.isBlank()
            ? null
            : publicBaseUrl.replaceAll("/+$", "");
    presignedUrlTtl = presignedUrlTtl == null ? DEFAULT_PRESIGNED_URL_TTL : presignedUrlTtl;
    if (presignedUrlTtl.isNegative()
        || presignedUrlTtl.isZero()
        || presignedUrlTtl.compareTo(Duration.ofDays(7)) > 0) {
      throw new IllegalArgumentException("app.storage.presigned-url-ttl は 0 より長く 7 日以内で設定してください");
    }
  }

  boolean hasStaticCredentials() {
    return accessKey != null && !accessKey.isBlank();
  }

  boolean usesPresignedUrls() {
    return publicBaseUrl == null;
  }
}
