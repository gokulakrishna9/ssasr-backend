package com.ssasr.cms.page;

import com.ssasr.cms.auth.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Tabs for signed-in users. Deleting is ADMIN only. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminTabController {
  private final TabService service;

  public AdminTabController(TabService service) {
    this.service = service;
  }

  @PostMapping("/pages/{pageId}/tabs")
  public Mono<ResponseEntity<TabView>> create(@AuthenticationPrincipal Jwt jwt, @PathVariable long pageId,
      @Valid @RequestBody CreateTabRequest request) {
    return service.create(pageId, request, CurrentUser.of(jwt).id()).map(created ->
        ResponseEntity.status(HttpStatus.CREATED).header("Location", "/api/v1/admin/pages/" + pageId).body(created));
  }

  @PutMapping("/pages/{pageId}/tabs/order")
  public Mono<List<TabView>> reorder(@AuthenticationPrincipal Jwt jwt, @PathVariable long pageId, @Valid @RequestBody OrderRequest request) {
    return service.reorder(pageId, request, CurrentUser.of(jwt).id());
  }

  /** Switch the built-in layout of a tab off or on (Requirement 17.10). ADMIN only. */
  @PutMapping("/tabs/{id}/built-in-layout")
  @PreAuthorize("hasRole('ADMIN')")
  public Mono<TabView> builtInLayout(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody BuiltInLayoutRequest request) {
    return service.setBuiltInLayout(id, request, CurrentUser.of(jwt).id());
  }

  @PutMapping("/tabs/{id}")
  public Mono<TabView> update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody UpdateTabRequest request) {
    return service.update(id, request, CurrentUser.of(jwt).id());
  }

  @DeleteMapping("/tabs/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public Mono<ResponseEntity<Void>> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
    return service.delete(id, CurrentUser.of(jwt).id()).thenReturn(ResponseEntity.noContent().<Void>build());
  }
}