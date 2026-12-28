package com.ssasr.cms.page;

/**
 * A public answer with its ETag. {@code value} is null when the client's copy is still current (HTTP 304), which
 * is decided before the sections are read.
 */
public record Served<T>(String etag, T value) {
  public boolean notModified() {
    return value == null;
  }
}