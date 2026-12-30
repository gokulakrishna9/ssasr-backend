package com.ssasr.cms.site;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.testsupport.TestProps;
import com.ssasr.cms.testsupport.TestWebsite;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Feature: ssasr-single-image-and-layout, Property 1: For any request path, the answer is a file inside
 * SSASR_WEB_DIR, index.html, or a 4xx, never a file outside the directory. Validates: Requirements 2.6, 18.2
 *
 * <p>The router runs on its own (no Spring context), so a thousand paths take a second. Paths are built from pieces
 * that attackers use: dot segments, encoded and doubled dots, encoded slashes and backslashes, NUL, drive letters,
 * trailing dots and spaces, and the names of real files inside and outside the folder.
 */
class WebsitePathPropertyTest {

  private static final Path ROOT = TestWebsite.create();
  private static final WebsiteFiles FILES = new WebsiteFiles(TestProps.withWebDir(ROOT.toString()));
  private static final WebTestClient WEB = WebTestClient
      .bindToRouterFunction(new WebsiteRouter().websiteRoutes(FILES)).build();

  private static final List<String> PIECES = List.of(
      "..", ".", "%2e%2e", "%2E%2e", "%2e", "%252e%252e", "...", "%2f", "%2F", "%5c", "%5C", "%00", "%0a", "%20",
      "secret.txt", "dist", "index.html", "assets", "images", "ssasr-images", "IMAGES", "lab.jpg", "logo.png",
      "index-3f9a1c.js", "robots.txt", "sub", "C:", "c%3a", "::$DATA", "~", "a", "x.", "x ", "%zz", ";x", "?q=1", "#f");

  @Provide
  Arbitrary<String> paths() {
    Arbitrary<String> piece = Arbitraries.of(PIECES);
    Arbitrary<String> separator = Arbitraries.of("/", "/", "/", "//", "%2f", "\\");
    return piece.list().ofMinSize(0).ofMaxSize(7).flatMap(pieces -> separator.list().ofSize(pieces.size() + 1)
        .map(separators -> {
          StringBuilder path = new StringBuilder("/");
          for (int i = 0; i < pieces.size(); i++) {
            path.append(pieces.get(i));
            if (i < pieces.size() - 1) {
              path.append(separators.get(i));
            }
          }
          return path.toString();
        }));
  }

  @Property(tries = 1000)
  void theAnswerIsAFileInsideTheFolderTheSpaPageOrA4xx(@ForAll("paths") String path) {
    // A browser cannot send a raw backslash or a malformed URI; send what it would send, or skip the case.
    URI uri;
    try {
      uri = URI.create(path.replace("\\", "%5c"));
    } catch (IllegalArgumentException e) {
      uri = null;
    }
    Assume.that(uri != null);

    EntityExchangeResult<byte[]> result = WEB.get().uri(uri).exchange().expectBody().returnResult();
    int status = result.getStatus().value();
    byte[] bytes = result.getResponseBodyContent();
    String body = bytes == null ? "" : new String(bytes, StandardCharsets.UTF_8);

    assertThat(body).as(path).doesNotContain(TestWebsite.SECRET);
    if (status == 200) {
      boolean spaPage = body.contains(TestWebsite.INDEX_MARKER) && !body.contains(IndexHtml.PLACEHOLDER);
      boolean fileInside = TestWebsite.FILES.values().contains(body);
      assertThat(spaPage || fileInside).as("200 for %s must be the SPA page or a file of the build", path).isTrue();
    } else {
      assertThat(status).as(path).isBetween(400, 499);
    }
  }
}
