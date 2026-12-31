package com.ssasr.cms.chrome;

import com.ssasr.cms.auth.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * The header and footer for signed-in users (layout spec, Requirements 15.6, 15.7). EDITOR and ADMIN may save and
 * publish (owner, Q16); only an ADMIN may delete an item that is published, which the service checks.
 */
@RestController
@RequestMapping("/api/v1/admin/site-chrome")
public class AdminSiteChromeController {
  private final SiteChromeService service;

  public AdminSiteChromeController(SiteChromeService service) {
    this.service = service;
  }

  @GetMapping
  public Mono<SiteChromeView> draft() {
    return service.draft();
  }

  @PutMapping
  public Mono<SiteChromeView> save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SaveSiteChromeRequest request) {
    return service.save(request, CurrentUser.of(jwt));
  }

  @PostMapping("/publish")
  public Mono<SiteChromeView> publish(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PublishSiteChromeRequest request) {
    return service.publish(request, CurrentUser.of(jwt).id());
  }
}
