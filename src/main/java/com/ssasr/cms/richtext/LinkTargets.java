package com.ssasr.cms.richtext;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * Which link addresses a section may contain (Requirement 7.3): {@code https:}, {@code http:}, {@code mailto:},
 * {@code tel:}, or a path on this site that starts with a single {@code /}. Everything else is refused:
 * {@code javascript:}, {@code data:}, {@code vbscript:}, {@code file:}, a protocol-relative {@code //host}, a
 * backslash form (browsers read {@code /\host} as {@code //host}), anything with a space or control character
 * (browsers ignore tabs and line breaks inside an address, so {@code java<TAB>script:} would still run), and an
 * address with a user name or password in it.
 */
public final class LinkTargets {

  static final int MAX_LENGTH = 2000;
  private static final Set<String> SCHEMES = Set.of("https", "http", "mailto", "tel");

  private LinkTargets() {}

  /** Null when the address may be used, otherwise what is wrong with it. */
  public static String problem(String href) {
    if (href.isEmpty()) {
      return "must not be empty";
    }
    if (href.length() > MAX_LENGTH) {
      return "must be at most " + MAX_LENGTH + " characters";
    }
    for (int i = 0; i < href.length(); i++) {
      char c = href.charAt(i);
      if (Character.isISOControl(c) || Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\\') {
        return "must not contain spaces, control characters or backslashes";
      }
    }
    if (href.charAt(0) == '/') {
      return href.length() > 1 && href.charAt(1) == '/' ? "must not start with //" : parseProblem(href, null);
    }
    String scheme = schemeOf(href);
    if (scheme == null || !SCHEMES.contains(scheme)) {
      return "must start with https://, http://, mailto:, tel: or /";
    }
    return parseProblem(href, scheme);
  }

  /** The text before the first colon, lower-case, when it is a valid scheme name. */
  private static String schemeOf(String href) {
    int colon = href.indexOf(':');
    if (colon < 1) {
      return null;
    }
    String scheme = href.substring(0, colon);
    if (!Character.isLetter(scheme.charAt(0))) {
      return null;
    }
    for (int i = 1; i < scheme.length(); i++) {
      char c = scheme.charAt(i);
      if (!(Character.isLetterOrDigit(c) || c == '+' || c == '-' || c == '.')) {
        return null;
      }
    }
    return scheme.toLowerCase(Locale.ROOT);
  }

  private static String parseProblem(String href, String scheme) {
    URI uri;
    try {
      uri = new URI(href);
    } catch (URISyntaxException e) {
      return "is not a valid address";
    }
    if (scheme == null) {
      return null; // a path on this site
    }
    if (scheme.equals("http") || scheme.equals("https")) {
      if (uri.getHost() == null || uri.getHost().isEmpty()) {
        return "must name a host";
      }
      if (uri.getUserInfo() != null) {
        return "must not contain a user name or password";
      }
      return null;
    }
    // mailto: and tel: have no "//": the rest after the colon is the address or number.
    String rest = uri.getSchemeSpecificPart();
    return rest == null || rest.isBlank() ? "must name an address" : null;
  }
}
