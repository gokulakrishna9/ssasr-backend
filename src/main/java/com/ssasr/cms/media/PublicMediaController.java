package com.ssasr.cms.media;

import com.ssasr.cms.common.web.ETags;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * The image file for visitors. An image that is missing or not cleared gives the same 404. The stored file
 * name is unique and never reused, so it is a valid ETag; withdrawing clearance takes effect after the
 * cache lifetime (one day) in browsers that already hold the file.
 */
@RestController
@RequestMapping("/api/v1/media")
public class PublicMediaController {
  private final MediaService service;

  public PublicMediaController(MediaService service) {
    this.service = service;
  }

  @GetMapping("/{id}")
  public Mono<ResponseEntity<Resource>> file(@PathVariable long id,
      @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) List<String> ifNoneMatch) {
    return service.openForPublic(id).map(image -> {
      String etag = "\"" + image.media().getFileName() + "\"";
      ResponseEntity.BodyBuilder response = ETags.matches(ifNoneMatch, etag) ? ResponseEntity.status(HttpStatus.NOT_MODIFIED) : ResponseEntity.ok();
      response.eTag(etag).header(HttpHeaders.CACHE_CONTROL, "public, max-age=86400");
      if (ETags.matches(ifNoneMatch, etag)) {
        return response.<Resource>build();
      }
      return response
          .contentType(MediaType.parseMediaType(image.media().getContentType()))
          .header("Content-Disposition", "inline")
          .header("Content-Security-Policy", "default-src 'none'; sandbox")
          .body(image.file());
    });
  }
}
