package com.ssasr.cms.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

class SecurityHeadersTest {

  @WebBasicsTest
  @Nested
  class Defaults {
    @Autowired WebTestClient web;

    @Test
    void noSniffOnEveryResponseIncludingErrors() {
      for (String uri : new String[] {"/api/v1/test/ok", "/api/v1/test/boom", "/api/v1/nowhere", "/api/v1/admin/test"}) {
        web.get().uri(uri).exchange().expectHeader().valueEquals("X-Content-Type-Options", "nosniff");
      }
    }

    @Test
    void adminAndAuthPathsAreNeverCached() {
      web.get().uri("/api/v1/admin/test").exchange().expectHeader().valueEquals("Cache-Control", "no-store");
      web.get().uri("/api/v1/auth/test").exchange().expectHeader().valueEquals("Cache-Control", "no-store");
    }

    @Test
    void publicPathsAreLeftToTheirOwnCacheRules() {
      web.get().uri("/api/v1/test/ok").exchange().expectHeader().doesNotExist("Cache-Control");
    }

    @Test
    void noHstsUnlessEnabled() {
      web.get().uri("/api/v1/test/ok").exchange().expectHeader().doesNotExist("Strict-Transport-Security");
    }

    @Test
    void privatePathRule() {
      assertThat(com.ssasr.cms.common.web.SecurityHeadersFilter.isPrivate("/api/v1/admin/pages")).isTrue();
      assertThat(com.ssasr.cms.common.web.SecurityHeadersFilter.isPrivate("/api/v1/auth/login")).isTrue();
      assertThat(com.ssasr.cms.common.web.SecurityHeadersFilter.isPrivate("/api/v1/pages")).isFalse();
      assertThat(com.ssasr.cms.common.web.SecurityHeadersFilter.isPrivate("/api/v1/administrators")).isFalse();
    }
  }

  @WebBasicsTest
  @Nested
  @TestPropertySource(properties = "ssasr.security.hsts=true")
  class WithHsts {
    @Autowired WebTestClient web;

    @Test
    void hstsIsSentWhenEnabled() {
      web.get().uri("/api/v1/test/ok").exchange()
          .expectHeader().valueEquals("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
    }
  }
}
