package com.ssasr.cms.site;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Browser protections on every website response, that is every response to a path that is not reserved for the API
 * and operations (Requirement 4, design "Same site only"). The Content-Security-Policy allows scripts, styles, fonts,
 * images, media, workers and connections from this site only; the {@code index.html} responses add their nonce for
 * the styles that MUI writes at run time. HSTS comes from {@code SecurityHeadersFilter} in the prod profile.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 11)
public class WebsiteHeadersFilter implements WebFilter {

  /** The policy without the nonce. {@code data:} and {@code blob:} for images: admin previews use blob URLs. */
  static final String POLICY = "default-src 'self'; script-src 'self'; style-src 'self'%s; img-src 'self' data: blob:; "
      + "font-src 'self'; connect-src 'self'; media-src 'self'; worker-src 'self' blob:; frame-src 'none'; "
      + "object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'self'";

  public static String policy(String nonce) {
    return POLICY.formatted(nonce == null ? "" : " 'nonce-" + nonce + "'");
  }

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    String path = exchange.getRequest().getPath().pathWithinApplication().value();
    if (WebsitePaths.isReserved(path)) {
      return chain.filter(exchange);
    }
    exchange.getResponse().beforeCommit(() -> {
      HttpHeaders headers = exchange.getResponse().getHeaders();
      headers.set("Content-Security-Policy", policy(exchange.getAttribute(IndexHtml.NONCE_ATTRIBUTE)));
      headers.set("X-Content-Type-Options", "nosniff");
      headers.set("X-Frame-Options", "SAMEORIGIN");
      headers.set("Referrer-Policy", "strict-origin-when-cross-origin");
      headers.set("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
      return Mono.empty();
    });
    return chain.filter(exchange);
  }
}
