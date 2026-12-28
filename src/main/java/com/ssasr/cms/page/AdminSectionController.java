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

/** Sections for signed-in users. Deleting is ADMIN only. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminSectionController {
  private final SectionService service;

  public AdminSectionController(SectionService service) {
    this.service = service;
  }

  @PostMapping("/tabs/{tabId}/sections")
  public Mono<ResponseEntity<SectionChangeResponse>> create(@AuthenticationPrincipal Jwt jwt, @PathVariable long tabId,
      @Valid @RequestBody CreateSectionRequest request) {
    return service.create(tabId, request, CurrentUser.of(jwt).id()).map(created ->
        ResponseEntity.status(HttpStatus.CREATED).header("Location", "/api/v1/admin/sections/" + created.section().id()).body(created));
  }

  @PutMapping("/tabs/{tabId}/sections/order")
  public Mono<List<SectionView>> reorder(@AuthenticationPrincipal Jwt jwt, @PathVariable long tabId,
      @Valid @RequestBody SectionOrderRequest request) {
    return service.reorder(tabId, request, CurrentUser.of(jwt).id());
  }

  @PutMapping("/sections/{id}")
  public Mono<SectionChangeResponse> update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
      @Valid @RequestBody UpdateSectionRequest request) {
    return service.update(id, request, CurrentUser.of(jwt).id());
  }

  @DeleteMapping("/sections/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public Mono<ResponseEntity<Void>> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
    return service.delete(id, CurrentUser.of(jwt).id()).thenReturn(ResponseEntity.noContent().<Void>build());
  }
}