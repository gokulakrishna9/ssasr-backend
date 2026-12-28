package com.ssasr.cms.common.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * One log line per request: method, path, status, duration. Never the query string, a header or a body
 * (they can hold passwords, tokens or personal data).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RequestLogFilter implements WebFilter {

  static final Logger LOG = LoggerFactory.getLogger("com.ssasr.cms.request");

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    long start = System.nanoTime();
    return chain.filter(exchange).doFinally(signal -> {
      long millis = (System.nanoTime() - start) / 1_000_000;
      var status = exchange.getResponse().getStatusCode();
      LOG.info("{} {} -> {} in {} ms",
          exchange.getRequest().getMethod(),
          exchange.getRequest().getPath().pathWithinApplication().value(),
          status == null ? "no status" : status.value(),
          millis);
    });
  }
}
