package com.ssasr.cms.common;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

class CorsTest {

  @WebBasicsTest
  @Nested
  @TestPropertySource(properties = "ssasr.allowed-origins=https://site.example,http://localhost:5173")
  class WithConfiguredOrigins {
    @Autowired WebTestClient injected;
    WebTestClient web;

    @BeforeEach
    void absoluteUrls() {
      // CORS compares origins, so the request URI needs a host, as it always has on a real server.
      web = injected.mutate().baseUrl("http://localhost").build();
    }

    @Test
    void preflightFromAnAllowedOriginSucceeds() {
      web.options().uri("/api/v1/test/ok")
          .header("Origin", "https://site.example")
          .header("Access-Control-Request-Method", "PUT")
          .header("Access-Control-Request-Headers", "authorization,content-type")
          .exchange()
          .expectStatus().isOk()
          .expectHeader().valueEquals("Access-Control-Allow-Origin", "https://site.example")
          .expectHeader().valueEquals("Access-Control-Allow-Credentials", "true");
    }

    @Test
    void preflightFromAnUnknownOriginIsRejected() {
      web.options().uri("/api/v1/test/ok")
          .header("Origin", "https://evil.example")
          .header("Access-Control-Request-Method", "GET")
          .exchange()
          .expectStatus().isForbidden()
          .expectHeader().doesNotExist("Access-Control-Allow-Origin");
    }

    @Test
    void actualRequestFromAnUnknownOriginGetsNoCorsHeaders() {
      web.get().uri("/api/v1/test/ok").header("Origin", "https://evil.example").exchange()
          .expectHeader().doesNotExist("Access-Control-Allow-Origin");
    }

    @Test
    void actualRequestFromAnAllowedOriginExposesTheCorrelationHeader() {
      web.get().uri("/api/v1/test/ok").header("Origin", "http://localhost:5173").exchange()
          .expectStatus().isOk()
          .expectHeader().valueEquals("Access-Control-Allow-Origin", "http://localhost:5173")
          .expectHeader().value("Access-Control-Expose-Headers", v -> {
            if (!v.contains("X-Request-Id")) throw new AssertionError("X-Request-Id is not exposed: " + v);
          });
    }

    @Test
    void methodsOutsideTheListAreNotAllowed() {
      web.options().uri("/api/v1/test/ok")
          .header("Origin", "https://site.example")
          .header("Access-Control-Request-Method", "TRACE")
          .exchange().expectStatus().isForbidden();
    }
  }

  @WebBasicsTest
  @Nested
  class WithNoConfiguredOrigins {
    @Autowired WebTestClient injected;
    WebTestClient web;

    @BeforeEach
    void absoluteUrls() {
      // CORS compares origins, so the request URI needs a host, as it always has on a real server.
      web = injected.mutate().baseUrl("http://localhost").build();
    }

    @Test
    void crossOriginRequestsGetNoCorsHeaders() {
      web.get().uri("/api/v1/test/ok").header("Origin", "https://other.example").exchange()
          .expectHeader().doesNotExist("Access-Control-Allow-Origin");
    }
  }
}
