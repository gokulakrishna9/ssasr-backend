package com.ssasr.cms.testsupport;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** The leading bytes of the formats of the streaming upload (layout spec, Requirement 12.2), padded to a size. */
public final class FileSamples {
  private FileSamples() {}

  /** An MP4 file: an {@code ftyp} box, then filler bytes. */
  public static byte[] mp4(int size) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.writeBytes(new byte[] {0, 0, 0, 0x18});
    out.writeBytes("ftypisom".getBytes(StandardCharsets.US_ASCII));
    out.writeBytes(new byte[] {0, 0, 2, 0});
    out.writeBytes("isomiso2".getBytes(StandardCharsets.US_ASCII));
    return pad(out, size);
  }

  /** An EBML header with the given DocType ({@code webm}, or {@code matroska} for an MKV file). */
  public static byte[] ebml(String docType, int size) {
    byte[] type = docType.getBytes(StandardCharsets.US_ASCII);
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    body.writeBytes(new byte[] {0x42, (byte) 0x86, (byte) 0x81, 0x01}); // EBMLVersion 1
    body.writeBytes(new byte[] {0x42, (byte) 0xF7, (byte) 0x81, 0x01}); // EBMLReadVersion 1
    body.writeBytes(new byte[] {0x42, (byte) 0xF2, (byte) 0x81, 0x04}); // EBMLMaxIDLength 4
    body.writeBytes(new byte[] {0x42, (byte) 0xF3, (byte) 0x81, 0x08}); // EBMLMaxSizeLength 8
    body.writeBytes(new byte[] {0x42, (byte) 0x82, (byte) (0x80 | type.length)}); // DocType
    body.writeBytes(type);
    body.writeBytes(new byte[] {0x42, (byte) 0x87, (byte) 0x81, 0x04}); // DocTypeVersion 4
    body.writeBytes(new byte[] {0x42, (byte) 0x85, (byte) 0x81, 0x02}); // DocTypeReadVersion 2
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.writeBytes(new byte[] {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) (0x80 | body.size())});
    out.writeBytes(body.toByteArray());
    return pad(out, size);
  }

  public static byte[] webm(int size) {
    return ebml("webm", size);
  }

  public static byte[] pdf(int size) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.writeBytes("%PDF-1.7\n%\u00e2\u00e3\n".getBytes(StandardCharsets.ISO_8859_1));
    return pad(out, size);
  }

  private static byte[] pad(ByteArrayOutputStream out, int size) {
    byte[] start = out.toByteArray();
    byte[] all = new byte[Math.max(size, start.length)];
    System.arraycopy(start, 0, all, 0, start.length);
    for (int i = start.length; i < all.length; i++) {
      all[i] = (byte) (i * 31);
    }
    return all;
  }
}
