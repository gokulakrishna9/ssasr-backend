package com.ssasr.cms.site;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import com.ssasr.cms.common.WebBasicsTest;
import com.ssasr.cms.testsupport.TestWebsite;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Requirements 2, 3 and 6 on the web layer: the website files, the SPA fallback, the cache rules and the path checks.
 * The slice has no database at all, so these tests also show that the website is served while the database is down
 * (Requirement 6.4). Compression and real HEAD answers need a real server: {@link WebsiteServerTest}.
 */
@WebBasicsTest
@Import({WebsiteRouter.class, WebsiteFiles.class})
class WebsiteRouterTest {

  static final Path ROOT = TestWebsite.create();

  @DynamicPropertySource
  static void website(DynamicPropertyRegistry registry) {
    registry.add("ssasr.web.dir", ROOT::toString);
  }

  @Autowired WebTestClient web;

  private EntityExchangeResult<byte[]> get(String rawPath) {
    return web.get().uri(URI.create(rawPath)).exchange().expectBody().returnResult();
  }

  private static String text(EntityExchangeResult<byte[]> result) {
    byte[] body = result.getResponseBodyContent();
    return body == null ? "" : new String(body, StandardCharsets.UTF_8);
  }

  // ---- files of the build ----

  @Test
  void aFileIsServedWithItsContentTypeAndCacheRule() {
    web.get().uri("/" + TestWebsite.BUNDLE).exchange()
        .expectStatus().isOk()
        .expectHeader().contentTypeCompatibleWith("text/javascript")
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable")
        .expectHeader().exists(HttpHeaders.ETAG)
        .expectHeader().exists(HttpHeaders.LAST_MODIFIED)
        .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
        .expectBody(String.class).isEqualTo(TestWebsite.BUNDLE_TEXT);
  }

  @Test
  void eachKindOfFileHasItsCacheRule() {
    web.get().uri("/assets/index-7b2e.css").exchange().expectStatus().isOk()
        .expectHeader().contentTypeCompatibleWith("text/css")
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable");
    web.get().uri("/assets/images/logo.png").exchange().expectStatus().isOk()
        .expectHeader().contentType(MediaType.IMAGE_PNG)
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "public, max-age=604800");
    web.get().uri("/ssasr-images/IMAGES/lab.jpg").exchange().expectStatus().isOk()
        .expectHeader().contentType(MediaType.IMAGE_JPEG)
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "public, max-age=604800");
    web.get().uri("/favicon.svg").exchange().expectStatus().isOk()
        .expectHeader().contentTypeCompatibleWith("image/svg+xml")
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "public, max-age=3600");
  }

  @Test
  void aConditionalRequestForAnUnchangedFileGets304() {
    EntityExchangeResult<byte[]> first = get("/" + TestWebsite.BUNDLE);
    String etag = first.getResponseHeaders().getETag();
    String lastModified = first.getResponseHeaders().getFirst(HttpHeaders.LAST_MODIFIED);

    web.get().uri("/" + TestWebsite.BUNDLE).header(HttpHeaders.IF_NONE_MATCH, etag).exchange()
        .expectStatus().isNotModified();
    web.get().uri("/" + TestWebsite.BUNDLE).header(HttpHeaders.IF_MODIFIED_SINCE, lastModified).exchange()
        .expectStatus().isNotModified();
    web.get().uri("/" + TestWebsite.BUNDLE).header(HttpHeaders.IF_NONE_MATCH, "\"other\"").exchange()
        .expectStatus().isOk();
  }

  @Test
  void headAnswersLikeGet() {
    web.head().uri("/" + TestWebsite.BUNDLE).exchange()
        .expectStatus().isOk()
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable");
    web.head().uri("/biophoton/about").exchange()
        .expectStatus().isOk()
        .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_HTML);
  }

  // ---- the SPA page ----

  @ParameterizedTest
  @ValueSource(strings = {"/", "/index.html", "/about", "/biophoton/about/history", "/admin", "/admin/pages",
      "/admin/pages/12", "/no-such-page", "/about/", "/sub", "/sub/", "/assets"})
  void pathsThatNameNoFileGetTheSpaPage(String path) {
    EntityExchangeResult<byte[]> result = get(path);
    assertThat(result.getStatus().value()).as(path).isEqualTo(200);
    assertThat(result.getResponseHeaders().getContentType()).isNotNull()
        .satisfies(type -> assertThat(type.isCompatibleWith(MediaType.TEXT_HTML)).isTrue());
    assertThat(result.getResponseHeaders().getCacheControl()).isEqualTo("no-cache");
    assertThat(result.getResponseHeaders().getETag()).as("never 304: a new nonce each time").isNull();
    assertThat(text(result)).contains(TestWebsite.INDEX_MARKER).doesNotContain(IndexHtml.PLACEHOLDER);
  }

  @Test
  void theSpaPageGetsANewNonceEveryTime() {
    String first = nonce(text(get("/about")));
    String second = nonce(text(get("/about")));
    assertThat(first).hasSize(24).isNotEqualTo(second);
  }

  @Test
  void theSpaPageIsSentInFullEvenForAConditionalRequest() {
    String date = DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now().plusYears(1));
    web.get().uri("/about").header(HttpHeaders.IF_MODIFIED_SINCE, date).header(HttpHeaders.IF_NONE_MATCH, "*")
        .exchange().expectStatus().isOk();
  }

  private static String nonce(String html) {
    Matcher m = Pattern.compile("<script[^>]*nonce=\"([^\"]+)\"").matcher(html);
    assertThat(m.find()).isTrue();
    return m.group(1);
  }

  // ---- 404 instead of the SPA page ----

  @ParameterizedTest
  @ValueSource(strings = {"/assets/missing.js", "/assets/images/missing.png", "/ssasr-images/none.jpg", "/assets/"})
  void missingAssetsGet404(String path) {
    EntityExchangeResult<byte[]> result = get(path);
    assertThat(result.getStatus().value()).as(path).isEqualTo(404);
    assertThat(text(result)).doesNotContain(TestWebsite.INDEX_MARKER);
  }

  @Test
  void unknownApiPathsStayProblemResponses() {
    for (String path : new String[] {"/api/v1/no-such-endpoint", "/api", "/api/v2/pages"}) {
      web.get().uri(path).exchange()
          .expectStatus().isNotFound()
          .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
          .expectBody().jsonPath("$.status").isEqualTo(404).jsonPath("$.correlationId").isNotEmpty();
    }
    web.get().uri("/api/v1/test/ok").exchange().expectStatus().isOk();
  }

  @Test
  void otherMethodsOnWebsitePathsAreRefused() {
    for (String path : new String[] {"/about", "/" + TestWebsite.BUNDLE, "/"}) {
      web.post().uri(path).exchange().expectStatus().value(s -> assertThat(s).as(path).isIn(404, 405));
      web.delete().uri(path).exchange().expectStatus().value(s -> assertThat(s).as(path).isIn(404, 405));
    }
  }

  // ---- paths that try to leave the folder ----

  @ParameterizedTest
  @ValueSource(strings = {"/../secret.txt", "/assets/../../secret.txt", "/%2e%2e/secret.txt", "/%2E%2E/secret.txt",
      "/assets/%2e%2e/%2e%2e/secret.txt", "/..%2fsecret.txt", "/..%2Fsecret.txt", "/..%5csecret.txt",
      "/assets%5c..%5c..%5csecret.txt", "/index.html%00.js", "/./index.html", "/assets//index-7b2e.css",
      "/robots.txt.", "/robots.txt%20", "/C:/Windows/win.ini", "/robots.txt::$DATA", "/a%0d%0ab"})
  void pathsThatTryToLeaveTheFolderAreRefused(String path) {
    // Spring Security's firewall already answers many of these with 400; the website checks answer the rest with
    // 404 (Requirement 2.6 allows either). Neither ever returns a file or the page.
    EntityExchangeResult<byte[]> result = get(path);
    assertThat(result.getStatus().value()).as(path).isIn(400, 404);
    assertThat(text(result)).doesNotContain(TestWebsite.SECRET).doesNotContain(TestWebsite.INDEX_MARKER);
  }

  @Test
  void aLinkThatLeadsOutOfTheFolderIsNotFollowed() {
    assumeThat(TestWebsite.linkOutside(ROOT, "leak.txt")).as("symbolic links allowed on this machine").isTrue();
    assertThat(text(get("/leak.txt"))).doesNotContain(TestWebsite.SECRET);
  }

  // ---- health ----

  @Test
  void healthzAnswersWithoutLogin() {
    web.get().uri("/healthz").exchange()
        .expectStatus().isOk()
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
        .expectBody(String.class).isEqualTo("ok\n");
  }
}
