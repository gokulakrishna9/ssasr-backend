package com.ssasr.cms.site;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.common.WebBasicsTest;
import java.net.URI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Requirement 4.7: API requests that change data must come from this site. */
class CrossSiteWriteFilterTest {

  private static final String WRITE = "/api/v1/test/body";

  private static WebTestClient.ResponseSpec post(WebTestClient web, String origin, String fetchSite) {
    WebTestClient.RequestBodySpec request = web.post().uri(WRITE).contentType(MediaType.APPLICATION_JSON);
    if (origin != null) {
      request = request.header("Origin", origin);
    }
    if (fetchSite != null) {
      request = request.header("Sec-Fetch-Site", fetchSite);
    }
    return request.bodyValue("{\"name\":\"x\"}").exchange();
  }

  private static void assertRefused(WebTestClient.ResponseSpec response) {
    response.expectStatus().isForbidden()
        .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .expectBody().jsonPath("$.code").isEqualTo(CrossSiteWriteFilter.CODE).jsonPath("$.correlationId").isNotEmpty();
  }

  private static void assertPassed(WebTestClient.ResponseSpec response) {
    response.expectStatus().value(status -> assertThat(status).isNotEqualTo(403));
  }

  /** The prod situation: no allowed origins, the site and the API on one origin. */
  @Nested
  @WebBasicsTest
  class OneOrigin {
    @Autowired WebTestClient injected;
    WebTestClient web;

    @BeforeEach
    void absoluteBaseUrl() {
      web = injected.mutate().baseUrl("http://localhost").build();
    }

    @Test
    void aWriteFromAnotherSiteIsRefused() {
      assertRefused(post(web, "https://evil.example", null));
      assertRefused(post(web, "http://localhost.evil.example", null));
      assertRefused(post(web, "http://localhost:8081", null));
      assertRefused(post(web, "https://localhost", null));
      assertRefused(post(web, "null", null));
      assertRefused(post(web, "not an origin", null));
      assertRefused(post(web, null, "cross-site"));
      assertRefused(post(web, "http://localhost", "cross-site"));
    }

    @Test
    void aWriteFromThisSiteOrWithoutBrowserHeadersPasses() {
      assertPassed(post(web, "http://localhost", "same-origin"));
      assertPassed(post(web, "HTTP://LOCALHOST:80", null));
      assertPassed(post(web, null, null));
      assertPassed(post(web, null, "same-origin"));
      assertPassed(post(web, null, "none"));
    }

    @Test
    void readsAreNotChecked() {
      web.get().uri("/api/v1/test/ok").header("Origin", "https://evil.example").header("Sec-Fetch-Site", "cross-site")
          .exchange().expectStatus().isOk();
    }
  }

  /** The dev profile lists the Vite origins; a write from one of them passes. */
  @Nested
  @WebBasicsTest
  @TestPropertySource(properties = "ssasr.allowed-origins=http://localhost:5173")
  class DevOrigins {
    @Autowired WebTestClient injected;

    @Test
    void aListedOriginPasses() {
      WebTestClient web = injected.mutate().baseUrl("http://localhost:8080").build();
      assertPassed(post(web, "http://localhost:5173", "same-site"));
      assertRefused(post(web, "http://localhost:5174", null));
    }
  }

  @Test
  void originsAreNormalised() {
    assertThat(CrossSiteWriteFilter.normalise("HTTPS://SSASR.ORG:443")).isEqualTo("https://ssasr.org");
    assertThat(CrossSiteWriteFilter.normalise("http://ssasr.org:8080")).isEqualTo("http://ssasr.org:8080");
    assertThat(CrossSiteWriteFilter.normalise("https://ssasr.org/path")).isNull();
    assertThat(CrossSiteWriteFilter.normalise("https://user@ssasr.org")).isNull();
    assertThat(CrossSiteWriteFilter.normalise("ftp://ssasr.org")).isNull();
    assertThat(CrossSiteWriteFilter.normalise("null")).isNull();
    assertThat(CrossSiteWriteFilter.ownOrigin(URI.create("https://ssasr.org/api/v1/auth/login"))).isEqualTo("https://ssasr.org");
  }
}
