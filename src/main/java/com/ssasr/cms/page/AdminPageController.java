package com.ssasr.cms.page;

import com.ssasr.cms.auth.CurrentUser;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.common.paging.PageResponse;
import jakarta.validation.Valid;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Pages for signed-in users. Deleting is ADMIN only. */
@RestController
@RequestMapping("/api/v1/admin/pages")
public class AdminPageController {
  private final PageService service;

  public AdminPageController(PageService service) {
    this.service = service;
  }

  /** {@code sort} is {@code path}, {@code title} or {@code updatedAt} (default); {@code order} is {@code asc} or {@code desc} (default for updatedAt). */
  @GetMapping
  public Mono<PageResponse<PageView>> list(
      @RequestParam(required = false) Site site,
      @RequestParam(required = false) PageState state,
      @RequestParam(required = false) PageKind kind,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String sort,
      @RequestParam(required = false) String order,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer size) {
    PageSearch.Sort sortBy = sortOf(sort);
    boolean descending = order == null ? sortBy == PageSearch.Sort.UPDATED_AT : descendingOf(order);
    return service.list(new PageSearch(site, state, kind, q, sortBy, descending), PageParams.of(page, size));
  }

  @GetMapping("/{id}")
  public Mono<PageDetailView> get(@PathVariable long id) {
    return service.get(id);
  }

  @PostMapping
  public Mono<ResponseEntity<PageChangeResponse>> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreatePageRequest request) {
    return service.create(request, CurrentUser.of(jwt).id()).map(created ->
        ResponseEntity.status(HttpStatus.CREATED).header("Location", "/api/v1/admin/pages/" + created.page().id()).body(created));
  }

  @PutMapping("/{id}")
  public Mono<PageChangeResponse> update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody UpdatePageRequest request) {
    return service.update(id, request, CurrentUser.of(jwt).id());
  }

  @PostMapping("/{id}/publish")
  public Mono<PageChangeResponse> publish(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
      @RequestBody(required = false) StateChangeRequest request) {
    return service.transition(id, PageStateMachine.Action.PUBLISH, request, CurrentUser.of(jwt).id());
  }

  @PostMapping("/{id}/unpublish")
  public Mono<PageChangeResponse> unpublish(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
      @RequestBody(required = false) StateChangeRequest request) {
    return service.transition(id, PageStateMachine.Action.UNPUBLISH, request, CurrentUser.of(jwt).id());
  }

  @PostMapping("/{id}/archive")
  public Mono<PageChangeResponse> archive(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
      @RequestBody(required = false) StateChangeRequest request) {
    return service.transition(id, PageStateMachine.Action.ARCHIVE, request, CurrentUser.of(jwt).id());
  }

  @PostMapping("/{id}/restore")
  public Mono<PageChangeResponse> restore(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
      @RequestBody(required = false) StateChangeRequest request) {
    return service.transition(id, PageStateMachine.Action.RESTORE, request, CurrentUser.of(jwt).id());
  }

  /** Switch the built-in layout of a page off or on (Requirement 14.4). ADMIN only; refused for the interleaved pages. */
  @PutMapping("/{id}/built-in-layout")
  @PreAuthorize("hasRole('ADMIN')")
  public Mono<PageChangeResponse> builtInLayout(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
      @Valid @RequestBody BuiltInLayoutRequest request) {
    return service.setBuiltInLayout(id, request, CurrentUser.of(jwt).id());
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public Mono<ResponseEntity<Void>> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
    return service.delete(id, CurrentUser.of(jwt).id()).thenReturn(ResponseEntity.noContent().<Void>build());
  }

  private static PageSearch.Sort sortOf(String sort) {
    if (sort == null || sort.isBlank()) {
      return PageSearch.Sort.UPDATED_AT;
    }
    return switch (sort) {
      case "path" -> PageSearch.Sort.PATH;
      case "title" -> PageSearch.Sort.TITLE;
      case "updatedAt" -> PageSearch.Sort.UPDATED_AT;
      default -> throw InvalidRequestException.of("sort", "must be path, title or updatedAt");
    };
  }

  private static boolean descendingOf(String order) {
    return switch (order.toLowerCase(Locale.ROOT)) {
      case "asc" -> false;
      case "desc" -> true;
      default -> throw InvalidRequestException.of("order", "must be asc or desc");
    };
  }
}