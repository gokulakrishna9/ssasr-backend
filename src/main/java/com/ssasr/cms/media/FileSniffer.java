package com.ssasr.cms.media;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Decides the format of a video or document from its first bytes (layout spec, Requirement 12.2), never from its
 * name or declared type:
 *
 * <ul>
 *   <li>MP4: bytes 4 to 7 are {@code ftyp} (the ISO base media file box);
 *   <li>WebM: the EBML header {@code 1A 45 DF A3} with the DocType {@code webm} (Matroska files are not accepted);
 *   <li>PDF: the file starts with {@code %PDF-}.
 * </ul>
 */
public final class FileSniffer {
  private FileSniffer() {}

  /** How many leading bytes the checks need; fewer are enough for a file that is shorter. */
  public static final int HEAD_BYTES = 64;

  public record Result(MediaKind kind, String contentType, String extension) {}

  private static final byte[] EBML = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3};
  private static final byte[] PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] FTYP = "ftyp".getBytes(StandardCharsets.US_ASCII);

  public static Optional<Result> sniff(byte[] head, int length) {
    if (startsWith(head, length, 0, PDF)) {
      return Optional.of(new Result(MediaKind.DOCUMENT, "application/pdf", "pdf"));
    }
    if (length >= 12 && startsWith(head, length, 4, FTYP)) {
      return Optional.of(new Result(MediaKind.VIDEO, "video/mp4", "mp4"));
    }
    if (startsWith(head, length, 0, EBML) && "webm".equals(docType(head, length))) {
      return Optional.of(new Result(MediaKind.VIDEO, "video/webm", "webm"));
    }
    return Optional.empty();
  }

  private static boolean startsWith(byte[] head, int length, int offset, byte[] prefix) {
    if (length < offset + prefix.length) {
      return false;
    }
    for (int i = 0; i < prefix.length; i++) {
      if (head[offset + i] != prefix[i]) {
        return false;
      }
    }
    return true;
  }

  /** The DocType string of an EBML header (element id {@code 42 82}), or null when it is not in the head. */
  static String docType(byte[] head, int length) {
    for (int i = EBML.length; i + 2 < length; i++) {
      if (head[i] == 0x42 && head[i + 1] == (byte) 0x82) {
        int sizeByte = head[i + 2] & 0xFF;
        // a one-byte EBML size (1xxx xxxx); DocType values are short
        if ((sizeByte & 0x80) == 0) {
          return null;
        }
        int size = sizeByte & 0x7F;
        int start = i + 3;
        if (size == 0 || start + size > length) {
          return null;
        }
        return new String(head, start, size, StandardCharsets.US_ASCII);
      }
    }
    return null;
  }
}
