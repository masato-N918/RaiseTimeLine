package com.example.raisetimeline.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.GpsDirectory;
import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 画像の検証とメタデータの削除（NFR-05、F09 4章）。 */
class ImageProcessorTest {

  final ImageProcessor processor = new ImageProcessor();

  /** GIF も受け付ける、投稿画像（F04）相当のルール。 */
  static final ImagePolicy ALL_FORMATS =
      new ImagePolicy("images", Set.of(ImageFormat.values()), 5L * 1024 * 1024, "形式", "サイズ");

  // --- 形式・サイズ ---

  @Test
  void acceptsJpegPngWebpForAvatar() {
    assertThat(processor.process(TestImages.jpeg(8, 4), ImagePolicy.AVATAR))
        .satisfies(i -> {
          assertThat(i.format()).isEqualTo(ImageFormat.JPEG);
          assertThat(i.width()).isEqualTo(8);
          assertThat(i.height()).isEqualTo(4);
        });
    assertThat(processor.process(TestImages.png(3, 5), ImagePolicy.AVATAR).format())
        .isEqualTo(ImageFormat.PNG);
    assertThat(processor.process(TestImages.webp(), ImagePolicy.AVATAR))
        .satisfies(i -> {
          assertThat(i.format()).isEqualTo(ImageFormat.WEBP);
          assertThat(i.width()).isEqualTo(1);
          assertThat(i.height()).isEqualTo(1);
        });
  }

  @Test
  void rejectsGifForAvatarButAcceptsItForPosts() {
    byte[] gif = TestImages.gif(4, 4);
    assertError(() -> processor.process(gif, ImagePolicy.AVATAR), ErrorCode.UNSUPPORTED_IMAGE_TYPE);
    assertThat(processor.process(gif, ALL_FORMATS).format()).isEqualTo(ImageFormat.GIF);
  }

  /** 拡張子を .png に変えただけのテキストなど、中身が画像でないもの。 */
  @Test
  void rejectsNonImageContent() {
    byte[] text = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
    assertError(
        () -> processor.process(text, ImagePolicy.AVATAR), ErrorCode.UNSUPPORTED_IMAGE_TYPE);
    assertError(
        () -> processor.process(new byte[0], ImagePolicy.AVATAR), ErrorCode.UNSUPPORTED_IMAGE_TYPE);
  }

  /** 先頭だけ JPEG で、中身が壊れているもの。 */
  @Test
  void rejectsBrokenImage() {
    byte[] broken = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F'};
    assertError(
        () -> processor.process(broken, ImagePolicy.AVATAR), ErrorCode.UNSUPPORTED_IMAGE_TYPE);
  }

  @Test
  void rejectsTooLargeFile() {
    byte[] big = new byte[(int) ImagePolicy.AVATAR.maxBytes() + 1];
    byte[] jpeg = TestImages.jpeg(4, 4);
    System.arraycopy(jpeg, 0, big, 0, jpeg.length);
    assertError(() -> processor.process(big, ImagePolicy.AVATAR), ErrorCode.IMAGE_TOO_LARGE);
  }

  @ParameterizedTest
  @ValueSource(ints = {ImagePolicy.MAX_DIMENSION + 1, 100_000})
  void rejectsTooManyPixels(int size) {
    byte[] png = TestImages.pngHeaderOnly(size, 10);
    assertError(() -> processor.process(png, ImagePolicy.AVATAR), ErrorCode.UNSUPPORTED_IMAGE_TYPE);
  }

  /** 幅・高さが 0 の画像は、形式が合っていても受け付けない。 */
  @ParameterizedTest
  @CsvSource({"0, 10", "10, 0"})
  void rejectsZeroDimension(int width, int height) {
    byte[] png = TestImages.pngHeaderOnly(width, height);
    assertError(() -> processor.process(png, ImagePolicy.AVATAR), ErrorCode.UNSUPPORTED_IMAGE_TYPE);
  }

  /** 中身が JPEG・PNG・GIF・WebP でもない RIFF（WAV など）。 */
  @Test
  void rejectsRiffThatIsNotWebp() {
    byte[] wav = "RIFF\0\0\0\0WAVEfmt ".getBytes(StandardCharsets.ISO_8859_1);
    assertError(() -> processor.process(wav, ALL_FORMATS), ErrorCode.UNSUPPORTED_IMAGE_TYPE);
  }

  @Test
  void errorHasFieldAndMessageOfPolicy() {
    assertThatThrownBy(() -> processor.process(new byte[] {1, 2, 3}, ImagePolicy.AVATAR))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> {
              assertThat(ex.details()).hasSize(1);
              assertThat(ex.details().getFirst().field()).isEqualTo("avatar");
              assertThat(ex.details().getFirst().message())
                  .isEqualTo("JPEG・PNG・WebP の2MB以下の画像を選んでください");
            });
  }

  // --- メタデータの削除 ---

  @Test
  void removesExifAndGpsFromJpeg() throws Exception {
    byte[] original = TestImages.jpegWithExif(8, 4, 1);
    assertThat(read(original).getFirstDirectoryOfType(GpsDirectory.class)).isNotNull();

    ProcessedImage image = processor.process(original, ImagePolicy.AVATAR);

    Metadata metadata = read(image.data());
    assertThat(metadata.getFirstDirectoryOfType(ExifIFD0Directory.class)).isNull();
    assertThat(metadata.getFirstDirectoryOfType(GpsDirectory.class)).isNull();
    // 向きの補正が要らなければ、画素データには触れない（再エンコードしない）
    assertThat(image.data()).hasSize(original.length - (4 + 6 + TestImages.tiff(1).length));
    assertThat(decode(image.data()).getWidth()).isEqualTo(8);
  }

  /** スマホで縦に撮った写真（Orientation=6：右に 90 度回して表示する）。EXIF を消しても向きが保たれる。 */
  @Test
  void rotatesJpegByOrientationBeforeRemovingExif() throws Exception {
    byte[] original = TestImages.jpegWithExif(16, 8, 6);

    ProcessedImage image = processor.process(original, ImagePolicy.AVATAR);

    assertThat(read(image.data()).getFirstDirectoryOfType(ExifIFD0Directory.class)).isNull();
    assertThat(image.width()).isEqualTo(8);
    assertThat(image.height()).isEqualTo(16);
    BufferedImage decoded = decode(image.data());
    assertThat(decoded.getWidth()).isEqualTo(8);
    assertThat(decoded.getHeight()).isEqualTo(16);
    // 元の左半分（赤）が上に、右半分（青）が下に来る
    assertThat(isReddish(decoded.getRGB(4, 3))).isTrue();
    assertThat(isReddish(decoded.getRGB(4, 12))).isFalse();
  }

  /** EXIF の向き 2〜8 すべて。元画像は 16x8 で左半分が赤・右半分が青。5〜8 は縦横が入れ替わる。 */
  @ParameterizedTest(name = "Orientation={0}")
  @CsvSource({
    // 向き, 幅, 高さ, 赤の点, 青の点
    "2, 16, 8, 12, 4, 3, 4", // 左右反転：赤が右へ
    "3, 16, 8, 12, 4, 3, 4", // 180 度：赤が右へ
    "4, 16, 8, 3, 4, 12, 4", // 上下反転：左右はそのまま
    "5, 8, 16, 4, 3, 4, 12", // 転置：赤が上へ
    "6, 8, 16, 4, 3, 4, 12", // 右に 90 度：赤が上へ
    "7, 8, 16, 4, 12, 4, 3", // 反転転置：赤が下へ
    "8, 8, 16, 4, 12, 4, 3", // 左に 90 度：赤が下へ
  })
  void appliesEveryOrientation(
      int orientation, int width, int height, int redX, int redY, int blueX, int blueY)
      throws Exception {
    ProcessedImage image =
        processor.process(TestImages.jpegWithExif(16, 8, orientation), ImagePolicy.AVATAR);

    assertThat(image.width()).isEqualTo(width);
    assertThat(image.height()).isEqualTo(height);
    BufferedImage decoded = decode(image.data());
    assertThat(decoded.getWidth()).isEqualTo(width);
    assertThat(decoded.getHeight()).isEqualTo(height);
    assertThat(isReddish(decoded.getRGB(redX, redY))).isTrue();
    assertThat(isReddish(decoded.getRGB(blueX, blueY))).isFalse();
    assertThat(read(image.data()).getFirstDirectoryOfType(ExifIFD0Directory.class)).isNull();
  }

  /** 範囲外の向き（0・9）は「補正なし」として扱い、再エンコードしない。 */
  @ParameterizedTest
  @ValueSource(ints = {0, 9})
  void ignoresOutOfRangeOrientation(int orientation) throws Exception {
    byte[] original = TestImages.jpegWithExif(16, 8, orientation);

    ProcessedImage image = processor.process(original, ImagePolicy.AVATAR);

    assertThat(image.width()).isEqualTo(16);
    assertThat(image.height()).isEqualTo(8);
    assertThat(image.data()).hasSize(original.length - (4 + 6 + TestImages.tiff(1).length));
  }

  @Test
  void removesTextAndExifChunksFromPng() {
    byte[] original = TestImages.pngWithMetadata(4, 4);

    ProcessedImage image = processor.process(original, ImagePolicy.AVATAR);

    String text = new String(image.data(), StandardCharsets.ISO_8859_1);
    assertThat(text).doesNotContain("tEXt", "eXIf", "secret");
    assertThat(image.data()).isEqualTo(TestImages.png(4, 4));
  }

  @Test
  void removesExifAndXmpChunksFromWebp() throws Exception {
    byte[] original = TestImages.webpWithMetadata();

    ProcessedImage image = processor.process(original, ImagePolicy.AVATAR);

    String text = new String(image.data(), StandardCharsets.ISO_8859_1);
    assertThat(text).doesNotContain("EXIF", "XMP ", "secret").contains("VP8X", "VP8L");
    // VP8X の EXIF・XMP フラグも下ろし、RIFF のサイズを書き直す
    int flags = image.data()[12 + 8] & 0xFF;
    assertThat(flags & 0x0C).isZero();
    int riffSize =
        (image.data()[4] & 0xFF)
            | (image.data()[5] & 0xFF) << 8
            | (image.data()[6] & 0xFF) << 16
            | (image.data()[7] & 0xFF) << 24;
    assertThat(riffSize).isEqualTo(image.data().length - 8);
    assertThat(read(image.data()).getFirstDirectoryOfType(ExifIFD0Directory.class)).isNull();
  }

  private static void assertError(Runnable action, ErrorCode code) {
    assertThatThrownBy(action::run)
        .isInstanceOfSatisfying(
            ApiException.class, ex -> assertThat(ex.errorCode()).isEqualTo(code));
  }

  private static Metadata read(byte[] data) throws Exception {
    return ImageMetadataReader.readMetadata(new ByteArrayInputStream(data), data.length);
  }

  private static BufferedImage decode(byte[] data) throws Exception {
    return ImageIO.read(new ByteArrayInputStream(data));
  }

  private static boolean isReddish(int rgb) {
    Color c = new Color(rgb);
    return c.getRed() > 200 && c.getBlue() < 80;
  }
}
