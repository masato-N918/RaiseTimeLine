package com.example.raisetimeline.storage;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** テスト用の画像ストレージ。保存した画像をメモリに持ち、何が残っているかを確かめられる。 */
public class InMemoryImageStorage implements ImageStorage {

  public static final String BASE_URL = "https://cdn.example.test";

  private final Map<String, StoredImage> objects = new ConcurrentHashMap<>();
  private volatile int putsBeforeFailure = -1;

  /** 保存された画像。 */
  public record StoredImage(byte[] data, String contentType) {}

  @Override
  public void put(String key, byte[] data, String contentType) {
    if (putsBeforeFailure == 0) {
      throw new ApiException(ErrorCode.STORAGE_ERROR);
    }
    if (putsBeforeFailure > 0) {
      putsBeforeFailure--;
    }
    objects.put(key, new StoredImage(data.clone(), contentType));
  }

  @Override
  public void delete(String key) {
    objects.remove(key);
  }

  @Override
  public String urlFor(String key) {
    return key == null ? null : BASE_URL + "/" + key;
  }

  public Set<String> keys() {
    return Set.copyOf(objects.keySet());
  }

  public StoredImage get(String key) {
    return objects.get(key);
  }

  /** count 回だけ保存に成功し、その次から STORAGE_ERROR にする（S3 の障害の再現）。 */
  public void failPutsAfter(int count) {
    putsBeforeFailure = count;
  }

  public void clear() {
    objects.clear();
    putsBeforeFailure = -1;
  }
}
