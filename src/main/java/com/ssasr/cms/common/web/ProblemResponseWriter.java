package com.ssasr.cms.common.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes an {@code application/problem+json} body directly to the response. For failures that happen in the
 * security filter chain (401 and 403), which is before any controller advice can run. Same shape as
 * {@code ApiExceptionHandler}: status, title, detail and the correlation ID.
 */
@Component
public class ProblemResponseWriter {

  private final JsonMapper json;

  public ProblemResponseWriter(JsonMapper json) {
    this.json = json;
  }

  public Mono<Void> write(ServerWebExchange exchange, HttpStatus status, String title, String detail, Map<String, Object> extra) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("type", "about:blank");
    body.put("title", title);
    body.put("status", status.value());
    body.put("detail", detail);
    body.put("correlationId", CorrelationIdFilter.idOf(exchange));
    if (extra != null) {
      body.putAll(extra);
    }
    var response = exchange.getResponse();
    response.setStatusCode(status);
    response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
    DataBuffer buffer = response.bufferFactory().wrap(json.writeValueAsBytes(body));
    return response.writeWith(Mono.just(buffer));
  }
}
