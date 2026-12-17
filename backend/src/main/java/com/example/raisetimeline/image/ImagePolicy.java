package com.example.raisetimeline.image;

import java.util.Set;

/**
 * 用途ごとの画像のルール（形式・サイズの上限とエラー時の文言）。
 *
 * @param field エラーの details に入れる項目名
 * @param formats 受け付ける形式
 * @param maxBytes 1 枚のファイルサイズの上限
 * @param unsupportedMessage 形式が違うときの文言
 * @param tooLargeMessage サイズを超えたときの文言
 */
public record ImagePolicy(
    String field,
    Set<ImageFormat> formats,
    long maxBytes,
    String unsupportedMessage,
    String tooLargeMessage) {

  /** 縦・横それぞれの上限（px）。巨大な画像でサーバのメモリを使い切らないようにする。 */
  public static final int MAX_DIMENSION = 8192;

  /** アイコン（F09 4章）：JPEG / PNG / WebP、2MB 以下。 */
  public static final ImagePolicy AVATAR =
      new ImagePolicy(
          "avatar",
          Set.of(ImageFormat.JPEG, ImageFormat.PNG, ImageFormat.WEBP),
          2L * 1024 * 1024,
          "JPEG・PNG・WebP の2MB以下の画像を選んでください",
          "JPEG・PNG・WebP の2MB以下の画像を選んでください");

  /** 投稿画像（F04 4章）：JPEG / PNG / GIF / WebP、1 枚 5MB 以下。 */
  public static final ImagePolicy POST =
      new ImagePolicy(
          "images",
          Set.of(ImageFormat.JPEG, ImageFormat.PNG, ImageFormat.GIF, ImageFormat.WEBP),
          5L * 1024 * 1024,
          "JPEG・PNG・GIF・WebP の画像を選んでください",
          "1枚5MB以下の画像を選んでください");

  /** 1 投稿に添付できる画像の枚数（F04 4章）。 */
  public static final int MAX_POST_IMAGES = 4;
}
