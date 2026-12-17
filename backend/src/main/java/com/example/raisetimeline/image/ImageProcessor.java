package com.example.raisetimeline.image;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.Directory;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.gif.GifHeaderDirectory;
import com.drew.metadata.jpeg.JpegDirectory;
import com.drew.metadata.png.PngDirectory;
import com.drew.metadata.webp.WebpDirectory;
import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * アップロードされた画像を検証し、保存できる形にする（NFR-05、F04・F09 共通）。
 *
 * <ol>
 *   <li>サイズの上限を確認する（超えたら 413 IMAGE_TOO_LARGE）
 *   <li>ファイルの中身（マジックナンバー）で形式を判定し、用途で許可された形式か確認する（違えば 400 UNSUPPORTED_IMAGE_TYPE）
 *   <li>幅・高さを読む（読めない・大きすぎるものも UNSUPPORTED_IMAGE_TYPE）
 *   <li>EXIF などのメタデータを取り除く。JPEG で向き（Orientation）が付いていたら、消す前に画素を回して向きを保つ
 * </ol>
 */
@Component
public class ImageProcessor {

  private static final Logger log = LoggerFactory.getLogger(ImageProcessor.class);
  private static final float JPEG_QUALITY = 0.92f;

  public ProcessedImage process(byte[] data, ImagePolicy policy) {
    if (data.length > policy.maxBytes()) {
      throw error(ErrorCode.IMAGE_TOO_LARGE, policy, policy.tooLargeMessage());
    }
    ImageFormat format =
        ImageFormat.detect(data)
            .filter(policy.formats()::contains)
            .orElseThrow(() -> unsupported(policy));
    try {
      Metadata metadata = readMetadata(data);
      int width = dimension(metadata, format, true);
      int height = dimension(metadata, format, false);
      if (width <= 0
          || height <= 0
          || width > ImagePolicy.MAX_DIMENSION
          || height > ImagePolicy.MAX_DIMENSION) {
        throw unsupported(policy);
      }
      byte[] stripped = ImageMetadataStripper.strip(data, format);
      int orientation = format == ImageFormat.JPEG ? orientation(metadata) : 1;
      if (orientation == 1) {
        return new ProcessedImage(stripped, format, width, height);
      }
      byte[] rotated = applyOrientation(stripped, orientation);
      if (rotated == null) {
        // CMYK の JPEG など Java で読めないものは、向きの補正をあきらめてそのまま保存する
        return new ProcessedImage(stripped, format, width, height);
      }
      boolean swapped = orientation >= 5;
      return new ProcessedImage(
          rotated, format, swapped ? height : width, swapped ? width : height);
    } catch (InvalidImageException ex) {
      log.debug("Invalid image", ex);
      throw unsupported(policy);
    }
  }

  private static Metadata readMetadata(byte[] data) {
    try {
      return ImageMetadataReader.readMetadata(new ByteArrayInputStream(data), data.length);
    } catch (ImageProcessingException | IOException | RuntimeException ex) {
      throw new InvalidImageException("Failed to read image metadata", ex);
    }
  }

  private static int dimension(Metadata metadata, ImageFormat format, boolean width) {
    Class<? extends Directory> type;
    int tag;
    switch (format) {
      case JPEG -> {
        type = JpegDirectory.class;
        tag = width ? JpegDirectory.TAG_IMAGE_WIDTH : JpegDirectory.TAG_IMAGE_HEIGHT;
      }
      case PNG -> {
        type = PngDirectory.class;
        tag = width ? PngDirectory.TAG_IMAGE_WIDTH : PngDirectory.TAG_IMAGE_HEIGHT;
      }
      case GIF -> {
        type = GifHeaderDirectory.class;
        tag = width ? GifHeaderDirectory.TAG_IMAGE_WIDTH : GifHeaderDirectory.TAG_IMAGE_HEIGHT;
      }
      case WEBP -> {
        type = WebpDirectory.class;
        tag = width ? WebpDirectory.TAG_IMAGE_WIDTH : WebpDirectory.TAG_IMAGE_HEIGHT;
      }
      default -> throw new IllegalStateException();
    }
    for (Directory directory : metadata.getDirectoriesOfType(type)) {
      Integer value = directory.getInteger(tag);
      if (value != null) {
        return value;
      }
    }
    // 形式は合っていても、幅・高さが読めないものは画像として扱わない
    throw new InvalidImageException("Image size not found");
  }

  private static int orientation(Metadata metadata) {
    ExifIFD0Directory exif = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
    Integer value = exif == null ? null : exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
    return value != null && value >= 1 && value <= 8 ? value : 1;
  }

  /** EXIF の Orientation（1〜8）に合わせて画素を回し、JPEG で書き直す。読めなければ null。 */
  private static byte[] applyOrientation(byte[] jpeg, int orientation) {
    BufferedImage source;
    try {
      source = ImageIO.read(new ByteArrayInputStream(jpeg));
    } catch (IOException | RuntimeException ex) {
      log.debug("Failed to decode JPEG for orientation", ex);
      return null;
    }
    if (source == null) {
      return null;
    }
    int w = source.getWidth();
    int h = source.getHeight();
    AffineTransform transform =
        switch (orientation) {
          case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0); // 左右反転
          case 3 -> new AffineTransform(-1, 0, 0, -1, w, h); // 180 度
          case 4 -> new AffineTransform(1, 0, 0, -1, 0, h); // 上下反転
          case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0); // 転置
          case 6 -> new AffineTransform(0, 1, -1, 0, h, 0); // 右に 90 度
          case 7 -> new AffineTransform(0, -1, -1, 0, h, w); // 反転転置
          case 8 -> new AffineTransform(0, -1, 1, 0, 0, w); // 左に 90 度
          default -> new AffineTransform();
        };
    boolean swapped = orientation >= 5;
    BufferedImage target =
        new BufferedImage(swapped ? h : w, swapped ? w : h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = target.createGraphics();
    try {
      g.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
      g.drawImage(source, transform, null);
    } finally {
      g.dispose();
    }
    return writeJpeg(target);
  }

  private static byte[] writeJpeg(BufferedImage image) {
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
      writer.setOutput(ios);
      ImageWriteParam param = writer.getDefaultWriteParam();
      param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      param.setCompressionQuality(JPEG_QUALITY);
      writer.write(null, new IIOImage(image, null, null), param);
    } catch (IOException ex) {
      throw new InvalidImageException("Failed to encode JPEG", ex);
    } finally {
      writer.dispose();
    }
    return out.toByteArray();
  }

  private static ApiException unsupported(ImagePolicy policy) {
    return error(ErrorCode.UNSUPPORTED_IMAGE_TYPE, policy, policy.unsupportedMessage());
  }

  private static ApiException error(ErrorCode code, ImagePolicy policy, String message) {
    return new ApiException(code, List.of(new FieldErrorDetail(policy.field(), message)));
  }
}
