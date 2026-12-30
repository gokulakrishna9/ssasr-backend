package com.ssasr.cms.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

@WebBasicsTest
class ErrorHandlingTest {

  @Autowired WebTestClient web;

  private WebTestClient.ResponseSpec get(String uri) {
    return web.get().uri(uri).exchange();
  }

  /** Every error answers application/problem+json with the status in the body and a correlation ID. */
  private WebTestClient.BodyContentSpec problem(WebTestClient.ResponseSpec spec, HttpStatus status) {
    return spec.expectStatus().isEqualTo(status)
        .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .expectBody()
        .jsonPath("$.status").isEqualTo(status.value())
        .jsonPath("$.correlationId").isNotEmpty();
  }

  @Test
  void notFoundIs404() {
    problem(get("/api/v1/test/not-found"), HttpStatus.NOT_FOUND).jsonPath("$.title").isEqualTo("Not found");
  }

  @Test
  void conflictIs409() {
    problem(get("/api/v1/test/conflict"), HttpStatus.CONFLICT).jsonPath("$.detail").isEqualTo("Path is already used");
  }

  @Test
  void staleVersionIs409AndDoesNotShowTheVersions() {
    String body = new String(problem(get("/api/v1/test/stale"), HttpStatus.CONFLICT).returnResult().getResponseBody());
    assertThat(body).doesNotContain("version 3").contains("Someone else changed this record");
  }

  @Test
  void duplicateKeyIs409AndDoesNotShowTheKey() {
    String body = new String(problem(get("/api/v1/test/duplicate"), HttpStatus.CONFLICT).returnResult().getResponseBody());
    assertThat(body).doesNotContain("uk_page_path").doesNotContain("/about");
  }

  @Test
  void aFailedCheckConstraintIs500NotConflict() {
    String body = new String(problem(get("/api/v1/test/check"), HttpStatus.INTERNAL_SERVER_ERROR).returnResult().getResponseBody());
    assertThat(body).doesNotContain("ck_section_body");
  }

  @Test
  void rateLimitIs429WithRetryAfter() {
    problem(get("/api/v1/test/limited"), HttpStatus.TOO_MANY_REQUESTS);
    get("/api/v1/test/limited").expectHeader().valueEquals("Retry-After", "90");
  }

  @Test
  void accessDeniedIs403() {
    problem(get("/api/v1/test/denied"), HttpStatus.FORBIDDEN).jsonPath("$.detail").isEqualTo("You do not have permission to do this.");
  }

  @Test
  void authenticationFailureIs401() {
    problem(get("/api/v1/test/unauthenticated"), HttpStatus.UNAUTHORIZED);
  }

  @Test
  void invalidRequestListsTheFields() {
    problem(get("/api/v1/test/invalid"), HttpStatus.BAD_REQUEST)
        .jsonPath("$.errors[0].field").isEqualTo("path")
        .jsonPath("$.errors[0].message").isEqualTo("must not be empty");
  }

  @Test
  void beanValidationListsEveryFailingField() {
    problem(web.post().uri("/api/v1/test/body").contentType(MediaType.APPLICATION_JSON)
        .bodyValue("{\"name\":\"\",\"title\":\"far too long\"}").exchange(), HttpStatus.BAD_REQUEST)
        .jsonPath("$.errors[?(@.field=='name')]").exists()
        .jsonPath("$.errors[?(@.field=='title')]").exists();
  }

  @Test
  void malformedJsonIs400() {
    problem(web.post().uri("/api/v1/test/body").contentType(MediaType.APPLICATION_JSON)
        .bodyValue("{not json").exchange(), HttpStatus.BAD_REQUEST);
  }

  @Test
  void missingBodyIs400() {
    problem(web.post().uri("/api/v1/test/body").contentType(MediaType.APPLICATION_JSON).exchange(), HttpStatus.BAD_REQUEST);
  }

  @Test
  void bodyOverTheLimitIs413() {
    // The JSON limit is 320 KB (room for a 256 KB component configuration, layout spec Requirement 11.5).
    String big = "{\"name\":\"" + "a".repeat(400 * 1024) + "\"}";
    problem(web.post().uri("/api/v1/test/body").contentType(MediaType.APPLICATION_JSON).bodyValue(big).exchange(),
        HttpStatus.CONTENT_TOO_LARGE);
  }

  @Test
  void unsupportedMediaTypeIs415() {
    problem(web.post().uri("/api/v1/test/body").contentType(MediaType.TEXT_PLAIN).bodyValue("hello").exchange(),
        HttpStatus.UNSUPPORTED_MEDIA_TYPE);
  }

  @Test
  void wrongMethodIs405() {
    problem(web.delete().uri("/api/v1/test/ok").exchange(), HttpStatus.METHOD_NOT_ALLOWED);
  }

  @Test
  void unknownRouteIs404InTheSameShape() {
    problem(get("/api/v1/does-not-exist"), HttpStatus.NOT_FOUND);
  }

  @Test
  void unexpectedErrorIs500WithoutStackSqlOrClassNames() {
    String body = new String(problem(get("/api/v1/test/boom"), HttpStatus.INTERNAL_SERVER_ERROR).returnResult().getResponseBody());
    assertThat(body)
        .doesNotContain("SELECT")
        .doesNotContain("password_hash")
        .doesNotContain("IllegalStateException")
        .doesNotContain("com.ssasr")
        .doesNotContain("stackTrace")
        .doesNotContain("\tat ");
  }

  // ---- paging parameters ----

  @Test
  void pagingDefaults() {
    get("/api/v1/test/page").expectStatus().isOk().expectBody()
        .jsonPath("$.page").isEqualTo(0).jsonPath("$.size").isEqualTo(20);
  }

  @Test
  void pagingRejectsBadValues() {
    for (String uri : new String[] {"?size=0", "?size=101", "?page=-1", "?size=0&page=-1"}) {
      problem(get("/api/v1/test/page" + uri), HttpStatus.BAD_REQUEST).jsonPath("$.errors").isNotEmpty();
    }
    get("/api/v1/test/page?size=100&page=3").expectStatus().isOk();
  }
}
