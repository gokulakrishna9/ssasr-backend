package com.ssasr.cms.common.web;

import com.ssasr.cms.common.config.SsasrProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Response headers from Requirement 11.3: {@code nosniff} everywhere, {@code no-store} on the auth and admin
 * paths, and {@code Strict-Transport-Security} when enabled (prod). Set just before the response is committed,
 * so the order against other filters does not matter. Public endpoints set their own cache headers.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SecurityHeadersFilter implements WebFilter {

  private final boolean hsts;

  public SecurityHeadersFilter(SsasrProperties properties) {
    this.hsts = properties.security().hsts();
  }

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    String path = exchange.getRequest().getPath().pathWithinApplication().value();
    exchange.getResponse().beforeCommit(() -> {
      HttpHeaders headers = exchange.getResponse().getHeaders();
      headers.set("X-Content-Type-Options", "nosniff");
      if (isPrivate(path)) {
        headers.set(HttpHeaders.CACHE_CONTROL, "no-store");
      }
      if (hsts) {
        headers.set("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
      }
      return Mono.empty();
    });
    return chain.filter(exchange);
  }

  public static boolean isPrivate(String path) {
    return path.equals("/api/v1/auth") || path.startsWith("/api/v1/auth/")
        || path.equals("/api/v1/admin") || path.startsWith("/api/v1/admin/");
  }
}
