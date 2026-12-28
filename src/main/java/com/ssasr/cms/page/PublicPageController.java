package com.ssasr.cms.page;

import com.ssasr.cms.common.web.ETags;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** The open endpoints for Visitors: one page by path, and the menu. Both send {@code ETag} and a 60-second {@code Cache-Control}. */
@RestController
@RequestMapping("/api/v1")
public class PublicPageController {
  static final String CACHE = "public, max-age=60";

  private final PublicPageService pages;
  private final NavigationService navigation;

  public PublicPageController(PublicPageService pages, NavigationService navigation) {
    this.pages = pages;
    this.navigation = navigation;
  }

  @GetMapping("/pages")
  public Mono<ResponseEntity<PublicPage>> page(@RequestParam String path,
      @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) List<String> ifNoneMatch) {
    return pages.find(path, etag -> ETags.matches(ifNoneMatch, etag)).map(served -> respond(served.etag(), served.value()));
  }

  @GetMapping("/navigation")
  public Mono<ResponseEntity<List<NavNode>>> navigation(
      @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) List<String> ifNoneMatch) {
    return navigation.current().map(snapshot ->
        respond(snapshot.etag(), ETags.matches(ifNoneMatch, snapshot.etag()) ? null : snapshot.nodes()));
  }

  private static <T> ResponseEntity<T> respond(String etag, T body) {
    ResponseEntity.BodyBuilder response = body == null ? ResponseEntity.status(HttpStatus.NOT_MODIFIED) : ResponseEntity.ok();
    response.eTag(etag).header(HttpHeaders.CACHE_CONTROL, CACHE);
    return body == null ? response.<T>build() : response.body(body);
  }
}