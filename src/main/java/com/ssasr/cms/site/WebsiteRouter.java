package com.ssasr.cms.site;

import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.RequestPredicate;
import org.springframework.web.reactive.function.server.RequestPredicates;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * Serves the website (Requirement 2, design "Serving the website"). WebFlux asks router functions before the
 * annotated controllers, so the website route matches only {@code GET} and {@code HEAD} on paths that are not
 * reserved for the API and operations; everything else reaches the controllers and the error handler as before.
 * Other methods on website paths match nothing and get 404 (Requirement 2.5).
 */
@Configuration(proxyBeanMethods = false)
public class WebsiteRouter {

  static final MediaType HTML = new MediaType("text", "html", StandardCharsets.UTF_8);

  @Bean
  RouterFunction<ServerResponse> websiteRoutes(WebsiteFiles files) {
    RequestPredicate getOrHead = RequestPredicates.method(HttpMethod.GET).or(RequestPredicates.method(HttpMethod.HEAD));
    RequestPredicate website = getOrHead
        .and(request -> files.available())
        .and(request -> !WebsitePaths.isReserved(rawPath(request)));
    return RouterFunctions
        // Kept for load balancers and monitors set up for the nginx image (Requirement 6.2). No login.
        .route(getOrHead.and(RequestPredicates.path("/healthz")), request -> ServerResponse.ok()
            .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .bodyValue("ok\n"))
        .andRoute(website, request -> serve(request, files));
  }

  private static String rawPath(ServerRequest request) {
    return request.requestPath().pathWithinApplication().value();
  }

  static Mono<ServerResponse> serve(ServerRequest request, WebsiteFiles files) {
    String raw = rawPath(request);
    return switch (WebsitePaths.parse(raw)) {
      case WebsitePaths.Refused refused -> ServerResponse.notFound().build();
      case WebsitePaths.Root root -> fallback(request, raw, files);
      case WebsitePaths.File file -> files.find(file.relative()).flatMap(found -> found.isEmpty()
          ? fallback(request, raw, files)
          : files.isIndex(found.get()) ? index(request, files) : file(request, raw, found.get()));
    };
  }

  /** A path that names no file: 404 under the asset folders, otherwise the SPA page (Requirements 2.2, 2.3). */
  private static Mono<ServerResponse> fallback(ServerRequest request, String raw, WebsiteFiles files) {
    return WebsitePaths.isAssetPath(raw) ? ServerResponse.notFound().build() : index(request, files);
  }

  /** {@code index.html} with a new nonce, never cached without revalidation (Requirements 3.3, 3.4, 4.3). */
  private static Mono<ServerResponse> index(ServerRequest request, WebsiteFiles files) {
    String nonce = IndexHtml.newNonce();
    request.exchange().getAttributes().put(IndexHtml.NONCE_ATTRIBUTE, nonce);
    return ServerResponse.ok()
        .contentType(HTML)
        .header(HttpHeaders.CACHE_CONTROL, "no-cache")
        .bodyValue(files.index().render(nonce));
  }

  /** A file of the build with its cache rule and validators; 304 for a matching conditional request. */
  private static Mono<ServerResponse> file(ServerRequest request, String raw, WebsiteFiles.Found found) {
    String etag = "\"" + Long.toHexString(found.size()) + "-" + Long.toHexString(found.lastModified().toEpochMilli()) + "\"";
    String cacheControl = WebsitePaths.cacheControl(raw);
    return request.checkNotModified(found.lastModified(), etag)
        .switchIfEmpty(Mono.defer(() -> ServerResponse.ok()
            .eTag(etag)
            .lastModified(found.lastModified())
            .header(HttpHeaders.CACHE_CONTROL, cacheControl)
            .body(BodyInserters.fromResource(new FileSystemResource(found.path())))));
  }
}
