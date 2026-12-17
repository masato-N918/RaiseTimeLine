package com.example.raisetimeline.image;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

/** テスト用の画像をコードで作る（バイナリのファイルをリポジトリに置かないため）。 */
public final class TestImages {

  private TestImages() {}

  /** 左半分が赤・右半分が青の JPEG。 */
  public static byte[] jpeg(int width, int height) {
    return write(twoColors(width, height), "jpeg");
  }

  /** 左半分が赤・右半分が青の PNG。 */
  public static byte[] png(int width, int height) {
    return write(twoColors(width, height), "png");
  }

  public static byte[] gif(int width, int height) {
    return write(twoColors(width, height), "gif");
  }

  /** EXIF（向き・GPS の緯度）を付けた JPEG。 */
  public static byte[] jpegWithExif(int width, int height, int orientation) {
    byte[] jpeg = jpeg(width, height);
    byte[] payload = concat("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1), tiff(orientation));
    ByteBuffer app1 = ByteBuffer.allocate(4 + payload.length);
    app1.put((byte) 0xFF).put((byte) 0xE1).putShort((short) (payload.length + 2)).put(payload);
    // SOI の直後に APP1 を差し込む
    return concat(slice(jpeg, 0, 2), app1.array(), slice(jpeg, 2, jpeg.length));
  }

  /** テキスト（tEXt）と EXIF（eXIf）のチャンクを付けた PNG。 */
  public static byte[] pngWithMetadata(int width, int height) {
    byte[] png = png(width, height);
    int afterIhdr = 8 + 12 + 13; // シグネチャ + IHDR
    return concat(
        slice(png, 0, afterIhdr),
        pngChunk("tEXt", "Comment\0secret".getBytes(StandardCharsets.ISO_8859_1)),
        pngChunk("eXIf", tiff(1)),
        slice(png, afterIhdr, png.length));
  }

  /** IHDR に書かれた幅・高さだけを持つ PNG（画素データなし）。 */
  public static byte[] pngHeaderOnly(int width, int height) {
    ByteBuffer ihdr = ByteBuffer.allocate(13);
    ihdr.putInt(width).putInt(height).put((byte) 8).put((byte) 2).put(new byte[3]);
    return concat(
        new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A},
        pngChunk("IHDR", ihdr.array()),
        pngChunk("IEND", new byte[0]));
  }

  /** 1x1 の WebP（ロスレス）。 */
  public static byte[] webp() {
    return riff(webpChunk("VP8L", VP8L_1X1));
  }

  /** EXIF・XMP のチャンクを付けた 1x1 の WebP（拡張形式）。 */
  public static byte[] webpWithMetadata() {
    byte[] vp8x = new byte[10];
    vp8x[0] = 0x08 | 0x04; // EXIF・XMP あり
    return riff(
        concat(
            webpChunk("VP8X", vp8x),
            webpChunk("VP8L", VP8L_1X1),
            webpChunk("EXIF", tiff(1)),
            webpChunk("XMP ", "<x:xmpmeta>secret</x:xmpmeta>".getBytes(StandardCharsets.UTF_8))));
  }

  private static final byte[] VP8L_1X1 = {
    0x2f,
    0x00,
    0x00,
    0x00,
    0x10,
    0x07,
    0x10,
    0x11,
    0x11,
    (byte) 0x88,
    (byte) 0x88,
    (byte) 0xfe,
    0x07
  };

  /** EXIF の本体（TIFF 形式）：IFD0 に Orientation と GPS IFD へのポインタ、GPS IFD に緯度の N/S。 */
  static byte[] tiff(int orientation) {
    ByteBuffer b = ByteBuffer.allocate(8 + 30 + 18).order(ByteOrder.BIG_ENDIAN);
    b.put((byte) 'M').put((byte) 'M').putShort((short) 0x2A).putInt(8);
    // IFD0（エントリ 2 件）
    b.putShort((short) 2);
    b.putShort((short) 0x0112)
        .putShort((short) 3)
        .putInt(1)
        .putShort((short) orientation)
        .putShort((short) 0);
    b.putShort((short) 0x8825).putShort((short) 4).putInt(1).putInt(38);
    b.putInt(0);
    // GPS IFD（エントリ 1 件）
    b.putShort((short) 1);
    b.putShort((short) 0x0001).putShort((short) 2).putInt(2).put((byte) 'N').put(new byte[3]);
    b.putInt(0);
    return b.array();
  }

  private static BufferedImage twoColors(int width, int height) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    g.setColor(Color.RED);
    g.fillRect(0, 0, width / 2, height);
    g.setColor(Color.BLUE);
    g.fillRect(width / 2, 0, width - width / 2, height);
    g.dispose();
    return image;
  }

  private static byte[] write(BufferedImage image, String format) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try {
      ImageIO.write(image, format, out);
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
    return out.toByteArray();
  }

  private static byte[] pngChunk(String type, byte[] data) {
    byte[] typeBytes = type.getBytes(StandardCharsets.ISO_8859_1);
    CRC32 crc = new CRC32();
    crc.update(typeBytes);
    crc.update(data);
    return ByteBuffer.allocate(12 + data.length)
        .putInt(data.length)
        .put(typeBytes)
        .put(data)
        .putInt((int) crc.getValue())
        .array();
  }

  private static byte[] webpChunk(String fourcc, byte[] data) {
    int padded = data.length + (data.length & 1);
    return ByteBuffer.allocate(8 + padded)
        .order(ByteOrder.LITTLE_ENDIAN)
        .put(fourcc.getBytes(StandardCharsets.ISO_8859_1))
        .putInt(data.length)
        .put(data)
        .array();
  }

  private static byte[] riff(byte[] chunks) {
    return ByteBuffer.allocate(12 + chunks.length)
        .order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".getBytes(StandardCharsets.ISO_8859_1))
        .putInt(4 + chunks.length)
        .put("WEBP".getBytes(StandardCharsets.ISO_8859_1))
        .put(chunks)
        .array();
  }

  static byte[] slice(byte[] data, int from, int to) {
    return java.util.Arrays.copyOfRange(data, from, to);
  }

  static byte[] concat(byte[]... parts) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (byte[] part : parts) {
      out.writeBytes(part);
    }
    return out.toByteArray();
  }
}
