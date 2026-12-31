package com.ssasr.cms.media;

import com.ssasr.cms.common.error.NotFoundException;
import com.ssasr.cms.common.web.ETags;
import java.util.List;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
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

  /**
   * Images and videos are shown in the page ({@code inline}); a document opened by its address is downloaded
   * ({@code attachment}), named after its title. The website's viewer fetches the bytes and is not affected.
   */
  static String disposition(Media m) {
    if (m.getKind() != MediaKind.DOCUMENT) {
      return "inline";
    }
    String title = m.getTitle() == null ? "" : m.getTitle().replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|]", " ").strip();
    String name = (title.isEmpty() ? "document-" + m.getId() : title) + ".pdf";
    boolean ascii = StandardCharsets.US_ASCII.newEncoder().canEncode(name);
    ContentDisposition.Builder builder = ContentDisposition.attachment();
    // a plain name for ASCII titles; others are sent encoded as UTF-8 (RFC 6266)
    return (ascii ? builder.filename(name) : builder.filename(name, StandardCharsets.UTF_8)).build().toString();
  }

  /**
   * The cleared file with this key, for the built-in pages (layout spec, Requirement 12.8). Cached for five minutes,
   * so a newly keyed video appears soon. Anything else, including a key in the wrong form, is 404.
   */
  @GetMapping("/key/{key}")
  public Mono<ResponseEntity<PublicMediaByKey>> byKey(@PathVariable String key) {
    if (!key.matches("[a-z0-9-]{1,60}")) {
      return Mono.error(new NotFoundException("File not found."));
    }
    return service.findPublicByKey(key)
        .switchIfEmpty(Mono.error(new NotFoundException("File not found.")))
        .map(found -> ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "public, max-age=300").body(found));
  }

  /**
   * Any kind of file. A video answers {@code Range} requests with 206 and the requested bytes, 416 for a range
   * outside the file, and sends {@code Accept-Ranges: bytes} (Spring's resource writer), so browsers can seek
   * (Requirement 12.5).
   */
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
          .header(HttpHeaders.CONTENT_DISPOSITION, disposition(image.media()))
          // a PDF opened in a tab runs in a sandbox without the site's origin (layout spec, Requirement 13.14)
          .header("Content-Security-Policy", "default-src 'none'; sandbox")
          .body(image.file());
    });
  }
}
