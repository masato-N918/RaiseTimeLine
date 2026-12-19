package com.example.raisetimeline.image;

import static com.example.raisetimeline.image.TestImages.concat;
import static com.example.raisetimeline.image.TestImages.slice;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * メタデータの削除（F04 4章）のうち、壊れた・珍しい形のファイルの扱い。
 *
 * <p>正常な画像からメタデータが消えることは ImageProcessorTest で確かめている。ここでは、どんな入力でも例外が InvalidImageException に限られる（＝
 * 400 UNSUPPORTED_IMAGE_TYPE になり、500 にならない）ことを確かめる。
 */
class ImageMetadataStripperTest {

  // --- JPEG ---

  @Test
  void keepsJpegFillBytesAndRestartMarkers() {
    byte[] jpeg = TestImages.jpeg(4, 4);
    // SOI の直後に、0xFF の詰め物付きの COM と、長さを持たない RST0 を差し込む
    byte[] fill = {(byte) 0xFF, (byte) 0xFF, (byte) 0xFE, 0x00, 0x04, 'h', 'i'};
    byte[] rst0 = {(byte) 0xFF, (byte) 0xD0};
    byte[] input = concat(slice(jpeg, 0, 2), fill, rst0, slice(jpeg, 2, jpeg.length));

    byte[] stripped = ImageMetadataStripper.strip(input, ImageFormat.JPEG);

    // COM（コメント）は消え、RST0 は残る
    assertThat(stripped).isEqualTo(concat(slice(jpeg, 0, 2), rst0, slice(jpeg, 2, jpeg.length)));
  }

  @Test
  void rejectsJpegWithoutMarker() {
    byte[] input = {(byte) 0xFF, (byte) 0xD8, 0x12, 0x34};
    assertInvalid(input, ImageFormat.JPEG, "Invalid JPEG marker");
  }

  @Test
  void rejectsJpegSegmentWithBadLength() {
    // APP0 の長さが 1（2 未満）
    assertInvalid(
        new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x01},
        ImageFormat.JPEG,
        "Invalid JPEG segment length");
    // APP0 の長さがファイルの終わりを越える
    assertInvalid(
        new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x00},
        ImageFormat.JPEG,
        "Invalid JPEG segment length");
  }

  @Test
  void rejectsJpegWithoutImageData() {
    // SOI と APP0 だけで、SOS（画素データ）がない
    assertInvalid(
        new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x02},
        ImageFormat.JPEG,
        "JPEG has no image data");
  }

  @Test
  void rejectsTruncatedJpeg() {
    // マーカーの途中で終わっている
    assertInvalid(
        new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00},
        ImageFormat.JPEG,
        "Truncated image");
  }

  // --- PNG ---

  @Test
  void dropsDataAfterPngIend() {
    byte[] png = TestImages.png(4, 4);

    byte[] stripped =
        ImageMetadataStripper.strip(
            concat(png, "trailing".getBytes(StandardCharsets.ISO_8859_1)), ImageFormat.PNG);

    assertThat(stripped).isEqualTo(png);
  }

  @Test
  void rejectsPngChunkBeyondEnd() {
    byte[] png = TestImages.png(4, 4);
    byte[] broken = png.clone();
    // IHDR の長さを大きく書き換える
    ByteBuffer.wrap(broken, 8, 4).putInt(0x7FFF_FFFF);
    assertInvalid(broken, ImageFormat.PNG, "Invalid PNG chunk length");
  }

  @Test
  void rejectsPngWithoutIend() {
    byte[] png = TestImages.png(4, 4);
    // 最後の IEND（12 バイト）を切り落とす
    assertInvalid(slice(png, 0, png.length - 12), ImageFormat.PNG, "PNG has no IEND chunk");
  }

  // --- WebP ---

  @Test
  void rejectsWebpChunkBeyondRiff() {
    byte[] webp = TestImages.webp();
    byte[] broken = webp.clone();
    // VP8L のサイズを大きく書き換える
    ByteBuffer.wrap(broken, 16, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(1000);
    assertInvalid(broken, ImageFormat.WEBP, "Invalid WebP chunk length");
  }

  @Test
  void keepsWebpWithoutVp8xAndRewritesRiffSize() {
    byte[] webp = TestImages.webp();
    // 後ろにゴミが付いていても、RIFF のサイズまでしか読まない
    byte[] input = concat(webp, new byte[] {1, 2, 3});

    byte[] stripped = ImageMetadataStripper.strip(input, ImageFormat.WEBP);

    assertThat(stripped).isEqualTo(webp);
  }

  // --- GIF ---

  @Test
  void leavesGifAsIs() {
    byte[] gif = TestImages.gif(4, 4);
    assertThat(ImageMetadataStripper.strip(gif, ImageFormat.GIF)).isSameAs(gif);
  }

  private static void assertInvalid(byte[] data, ImageFormat format, String message) {
    assertThatThrownBy(() -> ImageMetadataStripper.strip(data, format))
        .isInstanceOf(InvalidImageException.class)
        .hasMessage(message);
  }
}
