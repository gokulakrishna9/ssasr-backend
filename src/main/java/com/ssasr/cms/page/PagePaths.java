package com.ssasr.cms.page;

import java.net.URI;
import java.net.URISyntaxException;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** The rules for page paths, tab slugs and link targets (Requirement 6.3, 6.7). */
public final class PagePaths {
  public static final int MAX_PATH = 200;
  public static final int MAX_SLUG = 60;
  /** One or more lower-case letters, digits or hyphens (Requirement 6.3, 6.7). */
  public static final String WORD_PATTERN = "[a-z0-9-]+";

  private static final Pattern SEGMENT = Pattern.compile(WORD_PATTERN);

  private PagePaths() {}

  /** {@code /} (home) or segments of {@link #WORD_PATTERN} separated by {@code /}; no trailing slash; at most 200 characters. */
  public static boolean isValidPath(String path) {
    if (path == null || path.isEmpty() || path.length() > MAX_PATH || path.charAt(0) != '/') {
      return false;
    }
    if (path.equals("/")) {
      return true;
    }
    for (String segment : path.substring(1).split("/", -1)) {
      if (!SEGMENT.matcher(segment).matches()) {
        return false;
      }
    }
    return true;
  }

  public static boolean isValidSlug(String slug) {
    return slug != null && slug.length() <= MAX_SLUG && SEGMENT.matcher(slug).matches();
  }

  /** A LINK entry points to a page path of this site or to an {@code http(s)} address with a host and no user name. */
  public static boolean isValidLinkTarget(String target) {
    if (target == null || target.isEmpty() || target.length() > MAX_PATH) {
      return false;
    }
    if (isValidPath(target)) {
      return true;
    }
    for (int i = 0; i < target.length(); i++) {
      if (Character.isWhitespace(target.charAt(i)) || Character.isISOControl(target.charAt(i)) || target.charAt(i) == '\\') {
        return false;
      }
    }
    try {
      URI uri = new URI(target);
      String scheme = uri.getScheme();
      return ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
          && uri.getHost() != null && uri.getUserInfo() == null;
    } catch (URISyntaxException e) {
      return false;
    }
  }

  /** The unique path of a LINK entry. It starts with an underscore, which no valid path segment can. */
  public static String linkPlaceholder(long pageId) {
    return "/_link/" + pageId;
  }

  /** A tab slug made from a title: accents removed, lower case, other characters become single hyphens. */
  public static String slugify(String title) {
    String plain = Normalizer.normalize(title == null ? "" : title, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    String slug = plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
    if (slug.length() > MAX_SLUG) {
      slug = slug.substring(0, MAX_SLUG).replaceAll("-+$", "");
    }
    return slug.isEmpty() ? "tab" : slug;
  }
}
