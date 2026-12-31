package com.ssasr.cms.media;

/**
 * What a media file is (layout spec, Requirements 12 and 13). Stored in {@code media.kind}; decided from the file's
 * bytes at upload, never from its name or declared type.
 */
public enum MediaKind {
  IMAGE,
  VIDEO,
  DOCUMENT
}
