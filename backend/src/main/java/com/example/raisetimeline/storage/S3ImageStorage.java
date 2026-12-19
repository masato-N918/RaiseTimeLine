package com.example.raisetimeline.storage;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** AWS SDK で S3 に画像を保存する。URL は CloudFront（publicBaseUrl）か、期限付きの署名付き URL で返す（StorageProperties）。 */
@Component
public class S3ImageStorage implements ImageStorage {

  private static final Logger log = LoggerFactory.getLogger(S3ImageStorage.class);

  /** キーに UUID を含み、同じ URL の中身は変わらないので長くキャッシュしてよい（docs/07_infrastructure.md）。 */
  private static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

  private final S3Client s3;
  private final S3Presigner presigner;
  private final StorageProperties properties;

  public S3ImageStorage(S3Client s3, S3Presigner presigner, StorageProperties properties) {
    this.s3 = s3;
    this.presigner = presigner;
    this.properties = properties;
  }

  @Override
  public void put(String key, byte[] data, String contentType) {
    try {
      s3.putObject(
          b ->
              b.bucket(properties.bucket())
                  .key(key)
                  .contentType(contentType)
                  .cacheControl(CACHE_CONTROL),
          RequestBody.fromBytes(data));
    } catch (SdkException ex) {
      log.atError()
          .addKeyValue("event", "storage.put.failure")
          .addKeyValue("key", key)
          .setCause(ex)
          .log("S3 への保存に失敗しました");
      throw new ApiException(ErrorCode.STORAGE_ERROR);
    }
  }

  @Override
  public void delete(String key) {
    try {
      s3.deleteObject(b -> b.bucket(properties.bucket()).key(key));
    } catch (SdkException ex) {
      // 消し残しは見えないだけで害はない。定期削除はスコープ外（F04 11章）なのでログで追えるようにする
      log.atWarn()
          .addKeyValue("event", "storage.delete.failure")
          .addKeyValue("key", key)
          .setCause(ex)
          .log("S3 からの削除に失敗しました");
    }
  }

  @Override
  public String urlFor(String key) {
    if (key == null) {
      return null;
    }
    if (!properties.usesPresignedUrls()) {
      return properties.publicBaseUrl() + "/" + key;
    }
    // 署名はローカルで計算するだけで、S3 への通信は発生しない
    return presigner
        .presignGetObject(b ->
            b.signatureDuration(properties.presignedUrlTtl())
                .getObjectRequest(r -> r.bucket(properties.bucket()).key(key)))
        .url()
        .toString();
  }
}
