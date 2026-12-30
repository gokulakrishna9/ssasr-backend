package com.ssasr.cms.component;

import java.util.Locale;

/**
 * The kind of a media file, as a component field asks for it. Until media records carry their own kind (videos,
 * layout spec task 9), it follows from the stored content type.
 */
public enum MediaKind {
  IMAGE,
  VIDEO,
  DOCUMENT;

  public static MediaKind ofContentType(String contentType) {
    String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
    if (type.startsWith("image/")) {
      return IMAGE;
    }
    if (type.startsWith("video/")) {
      return VIDEO;
    }
    return DOCUMENT;
  }
}
