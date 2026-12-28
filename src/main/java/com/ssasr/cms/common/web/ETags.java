package com.ssasr.cms.common.web;

import java.util.Arrays;
import java.util.List;

/** {@code If-None-Match} handling for the public endpoints (weak comparison, as RFC 9110 requires for GET). */
public final class ETags {
  private ETags() {}

  /** True when one of the header values is {@code *} or names {@code etag}, with or without the {@code W/} prefix. */
  public static boolean matches(List<String> ifNoneMatch, String etag) {
    if (ifNoneMatch == null || etag == null) {
      return false;
    }
    String wanted = strip(etag);
    return ifNoneMatch.stream()
        .flatMap(header -> Arrays.stream(header.split(",")))
        .map(String::strip)
        .anyMatch(token -> token.equals("*") || strip(token).equals(wanted));
  }

  private static String strip(String tag) {
    return tag.startsWith("W/") ? tag.substring(2) : tag;
  }
}