package com.example.raisetimeline.storage;

/**
 * 画像の保存先（S3 / S3 互換ストレージ）。テストではメモリ上の実装に差し替える（docs/06_tech_stack.md 3章）。
 *
 * <p>キー（保存場所）は {@code avatars/{userId}/{UUID}.png} のように呼び出し元が決める。DB にはキーだけを保存し、URL は表示のたびに {@link
 * #urlFor} で組み立てる（配信元が CloudFront に変わってもデータを直さなくてよい）。
 */
public interface ImageStorage {

  /** 画像を保存する。失敗したら {@code STORAGE_ERROR} の ApiException。 */
  void put(String key, byte[] data, String contentType);

  /** 画像を削除する。後片付けに使うので、失敗してもログに残すだけで例外にしない。 */
  void delete(String key);

  /** 画像の URL。key が null（未設定）なら null。 */
  String urlFor(String key);
}
