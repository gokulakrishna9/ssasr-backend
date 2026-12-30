package com.ssasr.cms.site;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.web.util.UriUtils;

/**
 * The rules for request paths of the website (Requirement 2.6). Pure string work: no file system. A path is either
 * refused (404), a request for {@code index.html} (the site root or a path ending in a slash), or a relative file
 * name made of checked segments.
 */
public final class WebsitePaths {

  /** What a request path asks for. */
  public sealed interface Parsed permits Refused, Root, File {}

  /** The path can never name a file of the website: answer 404. */
  public record Refused() implements Parsed {}

  /** {@code /} or a path that ends in a slash: no file name, so the SPA fallback answers. */
  public record Root() implements Parsed {}

  /** A relative file name such as {@code assets/index-abc.js}: segments joined with {@code /}. */
  public record File(String relative) implements Parsed {}

  private static final Refused REFUSED = new Refused();
  private static final Root ROOT = new Root();

  private WebsitePaths() {}

  /** Reserved for the API and operations: never answered with the website (glossary "Reserved_Path"). */
  public static boolean isReserved(String path) {
    return isUnder(path, "/api") || isUnder(path, "/actuator") || isUnder(path, "/webjars");
  }

  private static boolean isUnder(String path, String prefix) {
    return path.equals(prefix) || path.startsWith(prefix + "/");
  }

  /**
   * Checks a raw (still percent-encoded) path within the application. Refused: no leading slash, a backslash,
   * an encoded slash, backslash or NUL, malformed percent escapes, control characters, {@code :} (drive letters
   * and alternate data streams on Windows), {@code .} or {@code ..} segments, empty segments inside the path, and
   * segments that end in a dot or a space (Windows would ignore them and open another file).
   */
  public static Parsed parse(String rawPath) {
    if (rawPath == null || rawPath.isEmpty() || rawPath.charAt(0) != '/' || rawPath.indexOf('\\') >= 0) {
      return REFUSED;
    }
    String lower = rawPath.toLowerCase(Locale.ROOT);
    if (lower.contains("%2f") || lower.contains("%5c") || lower.contains("%00")) {
      return REFUSED;
    }
    if (rawPath.equals("/")) {
      return ROOT;
    }
    String[] raw = rawPath.substring(1).split("/", -1);
    StringBuilder relative = new StringBuilder();
    for (int i = 0; i < raw.length; i++) {
      boolean last = i == raw.length - 1;
      if (raw[i].isEmpty()) {
        if (last) {
          return ROOT;          // trailing slash
        }
        return REFUSED;         // "//" inside the path
      }
      String segment;
      try {
        segment = UriUtils.decode(raw[i], StandardCharsets.UTF_8);
      } catch (IllegalArgumentException e) {
        return REFUSED;
      }
      if (!cleanSegment(segment)) {
        return REFUSED;
      }
      if (!relative.isEmpty()) {
        relative.append('/');
      }
      relative.append(segment);
    }
    return new File(relative.toString());
  }

  private static boolean cleanSegment(String segment) {
    if (segment.equals(".") || segment.equals("..") || segment.endsWith(".") || segment.endsWith(" ")) {
      return false;
    }
    for (int i = 0; i < segment.length(); i++) {
      char c = segment.charAt(i);
      if (c < 0x20 || c == 0x7f || c == '/' || c == '\\' || c == ':') {
        return false;
      }
    }
    return true;
  }

  /** Requests under these folders that name no file get 404, not the SPA fallback (Requirement 2.3). */
  public static boolean isAssetPath(String rawPath) {
    return rawPath.startsWith("/assets/") || rawPath.startsWith("/ssasr-images/");
  }

  /** {@code Cache-Control} for a file of the build (Requirement 3, design "Caching and compression"). */
  public static String cacheControl(String rawPath) {
    if (rawPath.startsWith("/assets/images/") || rawPath.startsWith("/ssasr-images/")) {
      return "public, max-age=604800";
    }
    if (rawPath.startsWith("/assets/")) {
      return "public, max-age=31536000, immutable";
    }
    return "public, max-age=3600";
  }
}
