package com.ssasr.cms.common;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;

@WebBasicsTest
class CorrelationIdTest {

  private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

  @Autowired WebTestClient web;

  private ListAppender<ILoggingEvent> appender;
  private Logger apiLogger;

  @BeforeEach
  void attach() {
    apiLogger = (Logger) LoggerFactory.getLogger(TestApi.class);
    appender = new ListAppender<>();
    appender.start();
    apiLogger.addAppender(appender);
  }

  @AfterEach
  void detach() {
    apiLogger.detachAppender(appender);
  }

  private String responseId(String uri, String sentId) {
    WebTestClient.RequestHeadersSpec<?> request = web.get().uri(uri);
    if (sentId != null) {
      request = request.header("X-Request-Id", sentId);
    }
    return request.exchange().returnResult(String.class).getResponseHeaders().getFirst("X-Request-Id");
  }

  @Test
  void keepsAValidIncomingId() {
    assertThat(responseId("/api/v1/test/ok", "abcd-1234-efgh")).isEqualTo("abcd-1234-efgh");
  }

  @Test
  void generatesAnIdWhenNoneIsSent() {
    assertThat(responseId("/api/v1/test/ok", null)).matches(UUID_PATTERN);
  }

  @Test
  void replacesMalformedIds() {
    // too short, bad characters, too long, header-injection attempt
    for (String bad : new String[] {"abc", "bad id with spaces!", "a".repeat(65), "abcd-1234\r\nSet-Cookie: x=1"}) {
      String sent = bad.replace("\r\n", "");
      String id = responseId("/api/v1/test/ok", sent);
      assertThat(id).as("for %s", sent).isNotEqualTo(sent).matches(UUID_PATTERN);
    }
  }

  @Test
  void errorBodyCarriesTheSameIdAsTheHeader() {
    web.get().uri("/api/v1/test/boom").header("X-Request-Id", "req-0000-0001").exchange()
        .expectStatus().is5xxServerError()
        .expectHeader().valueEquals("X-Request-Id", "req-0000-0001")
        .expectBody().jsonPath("$.correlationId").isEqualTo("req-0000-0001");
  }

  @Test
  void logLinesOfTheRequestCarryTheIdEvenAfterAThreadSwitch() {
    web.get().uri("/api/v1/test/log").header("X-Request-Id", "req-0000-0002").exchange().expectStatus().isOk();
    assertThat(appender.list).isNotEmpty();
    assertThat(appender.list).allSatisfy(event ->
        assertThat(event.getMDCPropertyMap()).containsEntry("requestId", "req-0000-0002"));
  }
}
