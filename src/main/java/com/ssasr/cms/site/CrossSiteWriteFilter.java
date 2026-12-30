package com.ssasr.cms.site;

import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.common.web.ProblemResponseWriter;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Requirement 4.7: an API request that changes data must come from this site. Refused with 403 ({@code code:
 * CROSS_SITE_REQUEST}) when the browser marks it {@code Sec-Fetch-Site: cross-site}, or when it carries an
 * {@code Origin} that is neither the request's own origin nor one of {@code SSASR_ALLOWED_ORIGINS} (the Vite dev
 * origins; the list must be empty in prod). {@code Origin: null} is refused too. A request without both headers
 * (curl, server-to-server) passes: a page of another site cannot send one in a current browser.
 *
 * <p>The request's own origin is scheme, host and port of the request. Behind the TLS proxy, the prod profile lets
 * Spring apply {@code X-Forwarded-Proto} and {@code X-Forwarded-Host} first ({@code server.forward-headers-strategy}).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class CrossSiteWriteFilter implements WebFilter {

  static final String CODE = "CROSS_SITE_REQUEST";
  private static final Set<HttpMethod> WRITES = Set.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE);

  private final ProblemResponseWriter problems;
  private final Set<String> allowed;

  public CrossSiteWriteFilter(ProblemResponseWriter problems, SsasrProperties properties) {
    this.problems = problems;
    List<String> origins = properties.allowedOrigins() == null ? List.of() : properties.allowedOrigins();
    this.allowed = origins.stream().map(CrossSiteWriteFilter::normalise).filter(o -> o != null).collect(Collectors.toSet());
  }

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    ServerHttpRequest request = exchange.getRequest();
    String path = request.getPath().pathWithinApplication().value();
    if (!WRITES.contains(request.getMethod()) || !(path.equals("/api") || path.startsWith("/api/"))) {
      return chain.filter(exchange);
    }
    if (isCrossSite(request)) {
      return problems.write(exchange, HttpStatus.FORBIDDEN, "Forbidden",
          "Requests that change data must come from this site.", Map.of("code", CODE));
    }
    return chain.filter(exchange);
  }

  boolean isCrossSite(ServerHttpRequest request) {
    String origin = request.getHeaders().getFirst(HttpHeaders.ORIGIN);
    String fetchSite = request.getHeaders().getFirst("Sec-Fetch-Site");
    String normalisedOrigin = origin == null ? null : normalise(origin);
    if (origin != null && normalisedOrigin != null && allowed.contains(normalisedOrigin)) {
      return false; // a listed development origin (dev profile only)
    }
    if (fetchSite != null && fetchSite.trim().equalsIgnoreCase("cross-site")) {
      return true;
    }
    if (origin == null) {
      return false;
    }
    return normalisedOrigin == null || !normalisedOrigin.equals(ownOrigin(request.getURI()));
  }

  static String ownOrigin(URI uri) {
    return normalise(uri.getScheme(), uri.getHost(), uri.getPort());
  }

  /** {@code scheme://host[:port]} in lower case without the default port, or null when it is not such an origin. */
  static String normalise(String origin) {
    if (origin == null || origin.isBlank() || origin.trim().equalsIgnoreCase("null")) {
      return null;
    }
    try {
      URI uri = new URI(origin.trim());
      if (uri.getRawPath() != null && !uri.getRawPath().isEmpty() || uri.getRawQuery() != null || uri.getRawUserInfo() != null) {
        return null;
      }
      return normalise(uri.getScheme(), uri.getHost(), uri.getPort());
    } catch (Exception e) {
      return null;
    }
  }

  private static String normalise(String scheme, String host, int port) {
    if (scheme == null || host == null) {
      return null;
    }
    String s = scheme.toLowerCase(Locale.ROOT);
    if (!s.equals("http") && !s.equals("https")) {
      return null;
    }
    boolean defaultPort = port == -1 || s.equals("http") && port == 80 || s.equals("https") && port == 443;
    return s + "://" + host.toLowerCase(Locale.ROOT) + (defaultPort ? "" : ":" + port);
  }
}
