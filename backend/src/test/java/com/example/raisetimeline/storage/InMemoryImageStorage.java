package com.example.raisetimeline.storage;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** テスト用の画像ストレージ。保存した画像をメモリに持ち、何が残っているかを確かめられる。 */
public class InMemoryImageStorage implements ImageStorage {

  public static final String BASE_URL = "https://cdn.example.test";

  private final Map<String, StoredImage> objects = new ConcurrentHashMap<>();

  /** 保存された画像。 */
  public record StoredImage(byte[] data, String contentType) {}

  @Override
  public void put(String key, byte[] data, String contentType) {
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

  public void clear() {
    objects.clear();
  }
}
