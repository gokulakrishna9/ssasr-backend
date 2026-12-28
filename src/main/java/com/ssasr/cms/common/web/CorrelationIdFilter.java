package com.ssasr.cms.common.web;

import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Gives every request a correlation ID (Requirement 11.5). A valid {@code X-Request-Id} header is kept,
 * otherwise a UUID is generated. The ID goes into the response header, the exchange attributes (for error
 * bodies) and the Reactor context (for the log MDC, see {@link ReactorContextConfig}).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter implements WebFilter {

  public static final String HEADER = "X-Request-Id";
  public static final String ATTRIBUTE = CorrelationIdFilter.class.getName() + ".id";
  /** Key in the Reactor context and the logging MDC. */
  public static final String CONTEXT_KEY = "requestId";

  private static final Pattern VALID = Pattern.compile("[A-Za-z0-9-]{8,64}");

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    String id = resolve(exchange.getRequest().getHeaders().getFirst(HEADER));
    exchange.getAttributes().put(ATTRIBUTE, id);
    exchange.getResponse().getHeaders().set(HEADER, id);
    return chain.filter(exchange).contextWrite(ctx -> ctx.put(CONTEXT_KEY, id));
  }

  static String resolve(String incoming) {
    return incoming != null && VALID.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
  }

  /** The correlation ID of the exchange, or null outside a request. */
  public static String idOf(ServerWebExchange exchange) {
    return exchange == null ? null : exchange.getAttribute(ATTRIBUTE);
  }
}
