package com.example.raisetimeline.image;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * 画像から EXIF などのメタデータ（撮影場所の GPS・撮影機器・日時・コメント）を取り除く（docs/06_tech_stack.md）。
 *
 * <p>画素データには触れず、メタデータの入った区画だけを抜く（再エンコードしないので画質が落ちない）。色の情報（ICC プロファイル）は残す。
 *
 * <ul>
 *   <li>JPEG：APP1（EXIF・XMP）、APP13（IPTC）、COM（コメント）のセグメント
 *   <li>PNG：eXIf、tEXt・zTXt・iTXt（テキスト）、tIME チャンク
 *   <li>WebP：EXIF、XMP チャンク（VP8X の対応するフラグも下ろす）
 *   <li>GIF：EXIF を持たないのでそのまま
 * </ul>
 */
final class ImageMetadataStripper {

  private static final Set<Integer> JPEG_DROPPED_MARKERS = Set.of(0xE1, 0xED, 0xFE);
  private static final Set<String> PNG_DROPPED_CHUNKS =
      Set.of("eXIf", "tEXt", "zTXt", "iTXt", "tIME");
  private static final Set<String> WEBP_DROPPED_CHUNKS = Set.of("EXIF", "XMP ");
  private static final int VP8X_FLAG_EXIF = 0x08;
  private static final int VP8X_FLAG_XMP = 0x04;

  private ImageMetadataStripper() {}

  static byte[] strip(byte[] data, ImageFormat format) {
    try {
      return switch (format) {
        case JPEG -> stripJpeg(data);
        case PNG -> stripPng(data);
        case WEBP -> stripWebp(data);
        case GIF -> data;
      };
    } catch (IndexOutOfBoundsException ex) {
      throw new InvalidImageException("Truncated image", ex);
    }
  }

  private static byte[] stripJpeg(byte[] data) {
    ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
    out.write(data, 0, 2); // SOI
    int pos = 2;
    while (pos < data.length) {
      if ((data[pos] & 0xFF) != 0xFF) {
        throw new InvalidImageException("Invalid JPEG marker");
      }
      int start = pos;
      while ((data[pos] & 0xFF) == 0xFF) {
        pos++; // 0xFF の詰め物は飛ばす
      }
      int marker = data[pos] & 0xFF;
      pos++;
      if (marker == 0xDA || marker == 0xD9) {
        // SOS 以降は画素データ。そのまま写す
        out.write(data, start, data.length - start);
        return out.toByteArray();
      }
      if ((marker >= 0xD0 && marker <= 0xD7) || marker == 0x01) {
        out.write(data, start, pos - start); // 長さを持たないマーカー
        continue;
      }
      int length = u16be(data, pos);
      int end = pos + length;
      if (length < 2 || end > data.length) {
        throw new InvalidImageException("Invalid JPEG segment length");
      }
      if (!JPEG_DROPPED_MARKERS.contains(marker)) {
        out.write(data, start, end - start);
      }
      pos = end;
    }
    throw new InvalidImageException("JPEG has no image data");
  }

  private static byte[] stripPng(byte[] data) {
    ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
    out.write(data, 0, 8); // シグネチャ
    int pos = 8;
    while (pos + 12 <= data.length) {
      long length = u32be(data, pos);
      String type = new String(data, pos + 4, 4, StandardCharsets.ISO_8859_1);
      long end = pos + 12 + length;
      if (end > data.length) {
        throw new InvalidImageException("Invalid PNG chunk length");
      }
      if (!PNG_DROPPED_CHUNKS.contains(type)) {
        out.write(data, pos, (int) (end - pos));
      }
      pos = (int) end;
      if (type.equals("IEND")) {
        return out.toByteArray(); // IEND より後ろのデータは捨てる
      }
    }
    throw new InvalidImageException("PNG has no IEND chunk");
  }

  private static byte[] stripWebp(byte[] data) {
    long riffEnd = Math.min(data.length, 8 + u32le(data, 4));
    ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
    out.write(data, 0, 12); // RIFF・サイズ・WEBP（サイズは最後に書き直す）
    int pos = 12;
    int vp8xFlagsAt = -1;
    while (pos + 8 <= riffEnd) {
      String fourcc = new String(data, pos, 4, StandardCharsets.ISO_8859_1);
      long size = u32le(data, pos + 4);
      if (pos + 8 + size > riffEnd) {
        throw new InvalidImageException("Invalid WebP chunk length");
      }
      // チャンクは偶数バイトにそろえてある（最後のチャンクの詰め物は省かれていることがある）
      long end = Math.min(pos + 8 + size + (size & 1), riffEnd);
      if (!WEBP_DROPPED_CHUNKS.contains(fourcc)) {
        if (fourcc.equals("VP8X")) {
          vp8xFlagsAt = out.size() + 8;
        }
        out.write(data, pos, (int) (end - pos));
      }
      pos = (int) end;
    }
    byte[] result = out.toByteArray();
    if (vp8xFlagsAt >= 0 && vp8xFlagsAt < result.length) {
      result[vp8xFlagsAt] &= (byte) ~(VP8X_FLAG_EXIF | VP8X_FLAG_XMP);
    }
    writeU32le(result, 4, result.length - 8);
    return result;
  }

  private static int u16be(byte[] b, int i) {
    return ((b[i] & 0xFF) << 8) | (b[i + 1] & 0xFF);
  }

  private static long u32be(byte[] b, int i) {
    return ((long) (b[i] & 0xFF) << 24)
        | ((b[i + 1] & 0xFF) << 16)
        | ((b[i + 2] & 0xFF) << 8)
        | (b[i + 3] & 0xFF);
  }

  private static long u32le(byte[] b, int i) {
    return (b[i] & 0xFF)
        | ((b[i + 1] & 0xFF) << 8)
        | ((b[i + 2] & 0xFF) << 16)
        | ((long) (b[i + 3] & 0xFF) << 24);
  }

  private static void writeU32le(byte[] b, int i, long value) {
    b[i] = (byte) value;
    b[i + 1] = (byte) (value >>> 8);
    b[i + 2] = (byte) (value >>> 16);
    b[i + 3] = (byte) (value >>> 24);
  }
}
