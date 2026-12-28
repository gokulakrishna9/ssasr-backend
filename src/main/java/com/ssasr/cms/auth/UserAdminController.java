package com.ssasr.cms.auth;

import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.common.paging.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** ADMIN only: both by the URL rule in {@link SecurityConfig} and by the method rule here. */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserAdminController {

  private final UserService users;

  public UserAdminController(UserService users) {
    this.users = users;
  }

  @GetMapping
  public Mono<PageResponse<UserResponse>> list(@RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
    return users.list(PageParams.of(page, size));
  }

  @PostMapping
  public Mono<ResponseEntity<UserChangeResponse>> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateUserRequest request) {
    return users.create(request, CurrentUser.of(jwt).id()).map(created ->
        ResponseEntity.status(HttpStatus.CREATED).header("Location", "/api/v1/admin/users/" + created.user().id()).body(created));
  }

  @PatchMapping("/{id}")
  public Mono<UserChangeResponse> update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody UpdateUserRequest request) {
    return users.update(id, request, CurrentUser.of(jwt).id());
  }
}
