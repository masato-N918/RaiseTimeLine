package com.example.raisetimeline.storage;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

/** AWS SDK で S3（ローカルは S3 互換ストレージ）に画像を保存する。 */
@Component
public class S3ImageStorage implements ImageStorage {

  private static final Logger log = LoggerFactory.getLogger(S3ImageStorage.class);

  /** キーに UUID を含み、同じ URL の中身は変わらないので長くキャッシュしてよい（docs/07_infrastructure.md）。 */
  private static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

  private final S3Client s3;
  private final StorageProperties properties;

  public S3ImageStorage(S3Client s3, StorageProperties properties) {
    this.s3 = s3;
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
      log.error("Failed to put object: {}", key, ex);
      throw new ApiException(ErrorCode.STORAGE_ERROR);
    }
  }

  @Override
  public void delete(String key) {
    try {
      s3.deleteObject(b -> b.bucket(properties.bucket()).key(key));
    } catch (SdkException ex) {
      // 消し残しは見えないだけで害はない。定期削除はスコープ外（F04 11章）なのでログで追えるようにする
      log.warn("Failed to delete object: {}", key, ex);
    }
  }

  @Override
  public String urlFor(String key) {
    return key == null ? null : properties.publicBaseUrl() + "/" + key;
  }
}
