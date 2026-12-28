package com.ssasr.cms.testsupport;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;

/** Small valid images of each accepted format. WebP has no encoder in the JDK, so its headers are written by hand. */
public final class ImageSamples {
  private ImageSamples() {}

  public static byte[] png(int width, int height) {
    return encode("png", width, height);
  }

  public static byte[] jpeg(int width, int height) {
    return encode("jpg", width, height);
  }

  public static byte[] gif(int width, int height) {
    return encode("gif", width, height);
  }

  private static byte[] encode(String format, int width, int height) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    for (int x = 0; x < width; x++) {
      for (int y = 0; y < height; y++) {
        image.setRGB(x, y, (x * 31 + y * 17) & 0xFFFFFF);
      }
    }
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      if (!ImageIO.write(image, format, out)) {
        throw new IllegalStateException("No writer for " + format);
      }
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Lossy WebP: a RIFF container with a "VP8 " chunk that has the frame tag, start code and size. */
  public static byte[] webpLossy(int width, int height) {
    byte[] chunk = new byte[10];
    chunk[0] = 0x10; // frame tag: key frame
    chunk[3] = (byte) 0x9D;
    chunk[4] = 0x01;
    chunk[5] = 0x2A;
    chunk[6] = (byte) width;
    chunk[7] = (byte) (width >> 8);
    chunk[8] = (byte) height;
    chunk[9] = (byte) (height >> 8);
    return riff("VP8 ", chunk);
  }

  /** Lossless WebP: signature 0x2F, then 14 bits each of width - 1 and height - 1. */
  public static byte[] webpLossless(int width, int height) {
    long bits = (width - 1) | ((long) (height - 1) << 14);
    byte[] chunk = {0x2F, (byte) bits, (byte) (bits >> 8), (byte) (bits >> 16), (byte) (bits >> 24), 0};
    return riff("VP8L", chunk);
  }

  /** Extended WebP: flags, then 24 bits each of width - 1 and height - 1. */
  public static byte[] webpExtended(int width, int height) {
    byte[] chunk = new byte[10];
    int w = width - 1;
    int h = height - 1;
    chunk[4] = (byte) w;
    chunk[5] = (byte) (w >> 8);
    chunk[6] = (byte) (w >> 16);
    chunk[7] = (byte) h;
    chunk[8] = (byte) (h >> 8);
    chunk[9] = (byte) (h >> 16);
    return riff("VP8X", chunk);
  }

  private static byte[] riff(String chunkType, byte[] chunk) {
    int padded = chunk.length + (chunk.length % 2);
    byte[] out = new byte[12 + 8 + padded];
    System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, out, 0, 4);
    putLe32(out, 4, out.length - 8);
    System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, out, 8, 4);
    System.arraycopy(chunkType.getBytes(StandardCharsets.US_ASCII), 0, out, 12, 4);
    putLe32(out, 16, chunk.length);
    System.arraycopy(chunk, 0, out, 20, chunk.length);
    return out;
  }

  private static void putLe32(byte[] a, int at, int v) {
    a[at] = (byte) v;
    a[at + 1] = (byte) (v >> 8);
    a[at + 2] = (byte) (v >> 16);
    a[at + 3] = (byte) (v >> 24);
  }

  /** The first {@code length} bytes. */
  public static byte[] head(byte[] data, int length) {
    return java.util.Arrays.copyOf(data, length);
  }

  public static byte[] text(String content) {
    return content.getBytes(StandardCharsets.UTF_8);
  }
}
