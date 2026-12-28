package com.ssasr.cms.auth;

import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthService auth;
  private final RefreshCookies cookies;

  public AuthController(AuthService auth, RefreshCookies cookies) {
    this.auth = auth;
    this.cookies = cookies;
  }

  @PostMapping("/login")
  public Mono<ResponseEntity<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
    return auth.login(request.email(), request.password()).map(this::withCookie);
  }

  /** Needs the cookie set by login. Rotates it: the old value stops working. */
  @PostMapping("/refresh")
  public Mono<ResponseEntity<LoginResponse>> refresh(ServerWebExchange exchange) {
    return auth.refresh(cookies.read(exchange)).map(this::withCookie);
  }

  @PostMapping("/logout")
  public Mono<ResponseEntity<Void>> logout(ServerWebExchange exchange) {
    return auth.logout(cookies.read(exchange)).thenReturn(
        ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookies.clear().toString()).<Void>build());
  }

  /** Allowed while a password change is required. Ends all other sessions and returns a fresh token pair. */
  @PostMapping("/change-password")
  public Mono<ResponseEntity<LoginResponse>> changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
    return auth.changePassword(CurrentUser.of(jwt).id(), request.currentPassword(), request.newPassword()).map(this::withCookie);
  }

  private ResponseEntity<LoginResponse> withCookie(AuthResult result) {
    return ResponseEntity.ok()
        .header(HttpHeaders.SET_COOKIE, cookies.set(result.refreshToken(), result.refreshMaxAge()).toString())
        .body(result.response());
  }
}
