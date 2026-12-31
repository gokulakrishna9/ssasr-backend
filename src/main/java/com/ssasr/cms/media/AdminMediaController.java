package com.ssasr.cms.media;

import com.ssasr.cms.auth.CurrentUser;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.common.paging.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.http.codec.multipart.Part;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** The media library for signed-in users. Clearing and deleting are ADMIN only. */
@RestController
@RequestMapping("/api/v1/admin/media")
public class AdminMediaController {
  private final MediaService service;

  public AdminMediaController(MediaService service) {
    this.service = service;
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Mono<ResponseEntity<MediaResponse>> upload(@AuthenticationPrincipal Jwt jwt, @RequestPart("file") Part part) {
    if (!(part instanceof FilePart file)) {
      return Mono.error(InvalidRequestException.of("file", "must be a file"));
    }
    return service.upload(file.content(), file.filename(), CurrentUser.of(jwt).id()).map(created ->
        ResponseEntity.status(HttpStatus.CREATED).header("Location", "/api/v1/admin/media/" + created.id()).body(created));
  }

  /**
   * A video (MP4, WebM) or PDF document as the raw request body (layout spec, Requirements 12.1 to 12.3 and 13), so a
   * large file is streamed to disk instead of passing through the multipart reader. {@code name} is the client's file
   * name, kept for display only.
   */
  @PostMapping("/files")
  public Mono<ResponseEntity<MediaResponse>> uploadFile(@AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = false) String name, ServerHttpRequest request) {
    long declared = request.getHeaders().getContentLength();
    return service.uploadFile(request.getBody(), declared >= 0 ? declared : null, name, CurrentUser.of(jwt).id())
        .map(created -> ResponseEntity.status(HttpStatus.CREATED).header("Location", "/api/v1/admin/media/" + created.id()).body(created));
  }

  @GetMapping
  public Mono<PageResponse<MediaResponse>> list(@RequestParam(required = false) Boolean cleared,
      @RequestParam(required = false) MediaKind kind,
      @RequestParam(required = false) String q, @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer size) {
    return service.list(cleared, kind, q, PageParams.of(page, size));
  }

  /** The key built-in pages find the file by, for example {@code lab-tour} (Requirement 12.8). ADMIN only. */
  @PutMapping("/{id}/key")
  @PreAuthorize("hasRole('ADMIN')")
  public Mono<MediaResponse> key(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
      @Valid @RequestBody MediaKeyRequest request) {
    return service.setKey(id, request, CurrentUser.of(jwt).id());
  }

  @GetMapping("/{id}")
  public Mono<MediaResponse> get(@PathVariable long id) {
    return service.get(id);
  }

  /** The file, also while it is not cleared, so an Editor can see what was uploaded. Never cached (SecurityHeadersFilter). */
  @GetMapping("/{id}/file")
  public Mono<ResponseEntity<org.springframework.core.io.Resource>> file(@PathVariable long id) {
    return service.openForAdmin(id).map(image -> ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(image.media().getContentType()))
        .header("Content-Disposition", "inline")
        .header("Content-Security-Policy", "default-src 'none'; sandbox")
        .body(image.file()));
  }

  @PutMapping("/{id}")
  public Mono<MediaResponse> update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
      @Valid @RequestBody UpdateMediaRequest request) {
    return service.update(id, request, CurrentUser.of(jwt).id());
  }

  @PutMapping("/{id}/copyright")
  @PreAuthorize("hasRole('ADMIN')")
  public Mono<MediaResponse> copyright(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
      @Valid @RequestBody CopyrightRequest request) {
    return service.setCopyright(id, request, CurrentUser.of(jwt).id());
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public Mono<ResponseEntity<Void>> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
    return service.delete(id, CurrentUser.of(jwt).id()).thenReturn(ResponseEntity.noContent().<Void>build());
  }
}
