package com.ssasr.cms.chrome;

import com.ssasr.cms.common.web.ETags;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

/**
 * The published header and footer for Visitors (layout spec, Requirement 15.8), in one answer. The {@code ETag} is a
 * hash of the answer, so it also moves when an image is cleared or loses its clearance. {@code no-cache}: a browser
 * keeps it but asks each time, and gets 304 while nothing changed.
 */
@RestController
public class PublicSiteChromeController {
  private final SiteChromeService service;

  public PublicSiteChromeController(SiteChromeService service) {
    this.service = service;
  }

  @GetMapping("/api/v1/site-chrome")
  public Mono<ResponseEntity<JsonNode>> siteChrome(
      @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) List<String> ifNoneMatch) {
    return service.published().map(p -> {
      ResponseEntity.BodyBuilder response = ETags.matches(ifNoneMatch, p.etag())
          ? ResponseEntity.status(HttpStatus.NOT_MODIFIED)
          : ResponseEntity.ok();
      response.eTag(p.etag()).header(HttpHeaders.CACHE_CONTROL, "no-cache");
      return ETags.matches(ifNoneMatch, p.etag()) ? response.<JsonNode>build() : response.body(p.content());
    });
  }
}
