package com.ssasr.cms.media;

/**
 * Decides what an uploaded file is from its bytes alone. The declared content type and the file name are
 * never consulted. Accepts JPEG, PNG, GIF and WebP, reads the pixel size from the header, and rejects files
 * that are cut short (a missing end marker) or that claim an unreasonable size.
 *
 * <p>This is not a decoder. It does not prove the pixels are valid. Files are served with
 * {@code nosniff} and a sandboxing Content-Security-Policy, so a file that passes here and is still not an
 * image cannot run as a page.
 */
public final class ImageSniffer {
  public static final int MAX_SIDE = 20_000;
  public static final long MAX_PIXELS = 100_000_000L;

  private ImageSniffer() {}

  /** What was found. {@code extension} has no dot. */
  public record Result(String contentType, String extension, int width, int height) {}

  /** The file is not an acceptable image. The message is safe to show to the user. */
  public static final class InvalidImageException extends Exception {
    public InvalidImageException(String message) {
      super(message);
    }
  }

  public static Result sniff(byte[] data) throws InvalidImageException {
    if (data == null || data.length == 0) {
      throw new InvalidImageException("The file is empty.");
    }
    Result result;
    if (isJpeg(data)) {
      result = jpeg(data);
    } else if (isPng(data)) {
      result = png(data);
    } else if (startsWith(data, "GIF87a") || startsWith(data, "GIF89a")) {
      result = gif(data);
    } else if (startsWith(data, 0, "RIFF") && startsWith(data, 8, "WEBP")) {
      result = webp(data);
    } else {
      throw new InvalidImageException("The file is not a JPEG, PNG, GIF or WebP image.");
    }
    checkSize(result.width(), result.height());
    return result;
  }

  private static void checkSize(int width, int height) throws InvalidImageException {
    if (width < 1 || height < 1) {
      throw new InvalidImageException("The image size cannot be read.");
    }
    if (width > MAX_SIDE || height > MAX_SIDE) {
      throw new InvalidImageException("The image is larger than %d pixels on a side.".formatted(MAX_SIDE));
    }
    if ((long) width * height > MAX_PIXELS) {
      throw new InvalidImageException("The image has more than %d million pixels.".formatted(MAX_PIXELS / 1_000_000));
    }
  }

  // ---- JPEG ----

  private static boolean isJpeg(byte[] d) {
    return d.length >= 3 && u8(d, 0) == 0xFF && u8(d, 1) == 0xD8 && u8(d, 2) == 0xFF;
  }

  private static Result jpeg(byte[] d) throws InvalidImageException {
    int pos = 2;
    int width = 0;
    int height = 0;
    boolean sizeSeen = false;
    while (true) {
      // find the next marker: 0xFF, any number of 0xFF fill bytes, then the marker code
      if (pos >= d.length || u8(d, pos) != 0xFF) {
        throw truncated();
      }
      while (pos < d.length && u8(d, pos) == 0xFF) {
        pos++;
      }
      if (pos >= d.length) {
        throw truncated();
      }
      int marker = u8(d, pos++);
      if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD8)) {
        continue; // markers without a length
      }
      if (marker == 0xD9) {
        throw new InvalidImageException("The JPEG has no image data.");
      }
      if (pos + 2 > d.length) {
        throw truncated();
      }
      int length = be16(d, pos);
      if (length < 2 || pos + length > d.length) {
        throw truncated();
      }
      boolean startOfFrame = marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
      if (startOfFrame) {
        if (length < 8) {
          throw truncated();
        }
        height = be16(d, pos + 3);
        width = be16(d, pos + 5);
        sizeSeen = true;
      }
      pos += length;
      if (marker == 0xDA) { // start of scan: the entropy-coded data follows, and must be closed by an end marker
        if (!sizeSeen) {
          throw new InvalidImageException("The image size cannot be read.");
        }
        for (int i = pos; i + 1 < d.length; i++) {
          if (u8(d, i) == 0xFF && u8(d, i + 1) == 0xD9) {
            return new Result("image/jpeg", "jpg", width, height);
          }
        }
        throw truncated();
      }
    }
  }

  // ---- PNG ----

  private static final int[] PNG_SIGNATURE = {0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

  private static boolean isPng(byte[] d) {
    if (d.length < PNG_SIGNATURE.length) {
      return false;
    }
    for (int i = 0; i < PNG_SIGNATURE.length; i++) {
      if (u8(d, i) != PNG_SIGNATURE[i]) {
        return false;
      }
    }
    return true;
  }

  private static Result png(byte[] d) throws InvalidImageException {
    // signature (8) + IHDR chunk (4 length, 4 type, 13 data, 4 CRC) + IEND chunk (12)
    if (d.length < 8 + 25 + 12 || !startsWith(d, 12, "IHDR") || be32(d, 8) != 13) {
      throw truncated();
    }
    if (!startsWith(d, d.length - 8, "IEND")) {
      throw truncated();
    }
    return new Result("image/png", "png", be32(d, 16), be32(d, 20));
  }

  // ---- GIF ----

  private static Result gif(byte[] d) throws InvalidImageException {
    if (d.length < 14 || u8(d, d.length - 1) != 0x3B) {
      throw truncated();
    }
    return new Result("image/gif", "gif", le16(d, 6), le16(d, 8));
  }

  // ---- WebP ----

  private static Result webp(byte[] d) throws InvalidImageException {
    if (d.length < 21) {
      throw truncated();
    }
    long riffSize = le32(d, 4) + 8L;
    if (riffSize > d.length) {
      throw truncated();
    }
    int width;
    int height;
    if (startsWith(d, 12, "VP8 ")) {
      // lossy: 3-byte frame tag, start code 9D 01 2A, then 14-bit width and height
      need(d, 30);
      if (u8(d, 23) != 0x9D || u8(d, 24) != 0x01 || u8(d, 25) != 0x2A) {
        throw new InvalidImageException("The WebP image size cannot be read.");
      }
      width = le16(d, 26) & 0x3FFF;
      height = le16(d, 28) & 0x3FFF;
    } else if (startsWith(d, 12, "VP8L")) {
      // lossless: signature 0x2F, then 14-bit (width - 1) and (height - 1)
      need(d, 25);
      if (u8(d, 20) != 0x2F) {
        throw new InvalidImageException("The WebP image size cannot be read.");
      }
      long bits = le32(d, 21);
      width = (int) (bits & 0x3FFF) + 1;
      height = (int) ((bits >> 14) & 0x3FFF) + 1;
    } else if (startsWith(d, 12, "VP8X")) {
      // extended: 24-bit (width - 1) and (height - 1) after four flag bytes
      need(d, 30);
      width = le24(d, 24) + 1;
      height = le24(d, 27) + 1;
    } else {
      throw new InvalidImageException("The WebP image size cannot be read.");
    }
    return new Result("image/webp", "webp", width, height);
  }

  // ---- bytes ----

  private static void need(byte[] d, int length) throws InvalidImageException {
    if (d.length < length) {
      throw truncated();
    }
  }

  private static InvalidImageException truncated() {
    return new InvalidImageException("The image file is incomplete or damaged.");
  }

  private static int u8(byte[] d, int i) {
    return d[i] & 0xFF;
  }

  private static int be16(byte[] d, int i) {
    return (u8(d, i) << 8) | u8(d, i + 1);
  }

  private static int be32(byte[] d, int i) {
    long v = ((long) u8(d, i) << 24) | (u8(d, i + 1) << 16) | (u8(d, i + 2) << 8) | u8(d, i + 3);
    return v > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) v; // a width this large fails the size check
  }

  private static int le16(byte[] d, int i) {
    return u8(d, i) | (u8(d, i + 1) << 8);
  }

  private static int le24(byte[] d, int i) {
    return u8(d, i) | (u8(d, i + 1) << 8) | (u8(d, i + 2) << 16);
  }

  private static long le32(byte[] d, int i) {
    return u8(d, i) | ((long) u8(d, i + 1) << 8) | ((long) u8(d, i + 2) << 16) | ((long) u8(d, i + 3) << 24);
  }

  private static boolean startsWith(byte[] d, String ascii) {
    return startsWith(d, 0, ascii);
  }

  private static boolean startsWith(byte[] d, int offset, String ascii) {
    if (offset < 0 || offset + ascii.length() > d.length) {
      return false;
    }
    for (int i = 0; i < ascii.length(); i++) {
      if (d[offset + i] != (byte) ascii.charAt(i)) {
        return false;
      }
    }
    return true;
  }
}
