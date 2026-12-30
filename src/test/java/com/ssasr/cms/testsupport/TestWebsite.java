package com.ssasr.cms.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * A small website build in a temporary folder, shaped like {@code web/dist}, with a secret file next to it (outside
 * the folder) that the website must never serve.
 */
public final class TestWebsite {

  /** Marker in index.html, so a test can tell the SPA page from a file. */
  public static final String INDEX_MARKER = "TEST-INDEX-PAGE";
  /** Content of the file outside the website folder. */
  public static final String SECRET = "TOP-SECRET-OUTSIDE-THE-WEBSITE";

  /** A JavaScript bundle larger than the 1 KB compression minimum. */
  public static final String BUNDLE = "assets/index-3f9a1c.js";
  public static final String BUNDLE_TEXT = "console.log('ssasr');\n".repeat(200);

  public static final Map<String, String> FILES = Map.of(
      "index.html", "<!doctype html><html><head><meta property=\"csp-nonce\" nonce=\"__CSP_NONCE__\">"
          + "<script type=\"module\" nonce=\"__CSP_NONCE__\" src=\"/" + BUNDLE + "\"></script></head>"
          + "<body>" + INDEX_MARKER + "</body></html>",
      BUNDLE, BUNDLE_TEXT,
      "assets/index-7b2e.css", "body{margin:0}",
      "assets/images/logo.png", "png-bytes",
      "ssasr-images/IMAGES/lab.jpg", "jpg-bytes",
      "favicon.svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"/>",
      "robots.txt", "User-agent: *\n");

  private TestWebsite() {}

  /** The website folder; its parent also holds {@code secret.txt}. */
  public static Path create() {
    try {
      Path parent = Files.createTempDirectory("ssasr-web-test");
      Files.writeString(parent.resolve("secret.txt"), SECRET, StandardCharsets.UTF_8);
      Path root = Files.createDirectories(parent.resolve("dist"));
      for (Map.Entry<String, String> file : FILES.entrySet()) {
        Path target = root.resolve(file.getKey());
        Files.createDirectories(target.getParent());
        Files.writeString(target, file.getValue(), StandardCharsets.UTF_8);
      }
      Files.createDirectories(root.resolve("sub"));   // a directory: never listed
      return root;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Tries to add a link inside the folder that points at the secret file; false where links are not allowed. */
  public static boolean linkOutside(Path root, String name) {
    try {
      Files.createSymbolicLink(root.resolve(name), root.getParent().resolve("secret.txt"));
      return true;
    } catch (IOException | UnsupportedOperationException | SecurityException e) {
      return false;
    }
  }
}
