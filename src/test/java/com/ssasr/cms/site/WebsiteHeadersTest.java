package com.ssasr.cms.site;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.common.WebBasicsTest;
import com.ssasr.cms.testsupport.TestWebsite;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Requirement 4.1 to 4.4 and 4.8: the same-site policy and the other browser protections on website responses. */
@WebBasicsTest
@Import({WebsiteRouter.class, WebsiteFiles.class})
class WebsiteHeadersTest {

  static final Path ROOT = TestWebsite.create();

  @DynamicPropertySource
  static void website(DynamicPropertyRegistry registry) {
    registry.add("ssasr.web.dir", ROOT::toString);
  }

  @Autowired WebTestClient web;

  private EntityExchangeResult<byte[]> get(String path) {
    return web.get().uri(path).exchange().expectBody().returnResult();
  }

  private static String csp(EntityExchangeResult<byte[]> result) {
    return result.getResponseHeaders().getFirst("Content-Security-Policy");
  }

  @Test
  void thePolicyAllowsOnlyThisSite() {
    String policy = csp(get("/" + TestWebsite.BUNDLE));
    assertThat(policy).contains("default-src 'self'", "script-src 'self';", "style-src 'self';", "img-src 'self' data: blob:",
        "font-src 'self'", "connect-src 'self'", "media-src 'self'", "worker-src 'self' blob:", "frame-src 'none'",
        "object-src 'none'", "base-uri 'self'", "form-action 'self'", "frame-ancestors 'self'");
    assertThat(policy).doesNotContain("unsafe-inline", "unsafe-eval", "nonce-", "*", "http:", "https:");
  }

  @Test
  void theSpaPageAllowsItsOwnNonceForStylesOnly() {
    EntityExchangeResult<byte[]> first = get("/about");
    EntityExchangeResult<byte[]> second = get("/about");
    String nonce = nonceInPage(first);
    assertThat(csp(first)).contains("style-src 'self' 'nonce-" + nonce + "';").contains("script-src 'self';");
    assertThat(nonceInPage(second)).isNotEqualTo(nonce);
    assertThat(csp(second)).contains("'nonce-" + nonceInPage(second) + "'").doesNotContain(nonce);
  }

  @Test
  void everyWebsiteResponseHasTheProtections() {
    for (String path : new String[] {"/", "/admin/pages", "/" + TestWebsite.BUNDLE, "/assets/missing.js", "/healthz"}) {
      HttpHeaders headers = get(path).getResponseHeaders();
      assertThat(headers.getFirst("Content-Security-Policy")).as(path).startsWith("default-src 'self'");
      assertThat(headers.getFirst("X-Content-Type-Options")).as(path).isEqualTo("nosniff");
      assertThat(headers.getFirst("X-Frame-Options")).as(path).isEqualTo("SAMEORIGIN");
      assertThat(headers.getFirst("Referrer-Policy")).as(path).isEqualTo("strict-origin-when-cross-origin");
      assertThat(headers.getFirst("Permissions-Policy")).as(path).isEqualTo("camera=(), microphone=(), geolocation=()");
      assertThat(headers.getFirst("Server")).as(path).isNull();
    }
  }

  @Test
  void apiResponsesKeepTheirOwnHeaders() {
    HttpHeaders headers = get("/api/v1/test/ok").getResponseHeaders();
    assertThat(headers.getFirst("Content-Security-Policy")).isNull();
    assertThat(headers.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(headers.getFirst("X-Frame-Options")).isEqualTo("SAMEORIGIN");
  }

  private static String nonceInPage(EntityExchangeResult<byte[]> result) {
    String html = new String(result.getResponseBodyContent(), StandardCharsets.UTF_8);
    Matcher m = Pattern.compile("property=\"csp-nonce\" nonce=\"([^\"]+)\"").matcher(html);
    assertThat(m.find()).isTrue();
    return m.group(1);
  }
}
