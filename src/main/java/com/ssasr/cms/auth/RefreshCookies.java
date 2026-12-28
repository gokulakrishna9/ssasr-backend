package com.ssasr.cms.auth;

import com.ssasr.cms.common.config.SsasrProperties;
import java.time.Duration;
import org.springframework.http.HttpCookie;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

/**
 * The refresh-token cookie: HttpOnly (script cannot read it), SameSite=Strict, limited to {@code /api/v1/auth}
 * so it is sent nowhere else. Secure everywhere except the dev profile.
 */
@Component
public class RefreshCookies {

  public static final String NAME = "ssasr_refresh";
  static final String PATH = "/api/v1/auth";

  private final boolean secure;

  public RefreshCookies(SsasrProperties properties) {
    this.secure = properties.security().secureCookies();
  }

  public ResponseCookie set(String rawToken, Duration maxAge) {
    return base(rawToken).maxAge(maxAge).build();
  }

  /** Tells the browser to forget the cookie. */
  public ResponseCookie clear() {
    return base("").maxAge(Duration.ZERO).build();
  }

  /** The token the browser sent, or null. */
  public String read(ServerWebExchange exchange) {
    HttpCookie cookie = exchange.getRequest().getCookies().getFirst(NAME);
    return cookie == null ? null : cookie.getValue();
  }

  private ResponseCookie.ResponseCookieBuilder base(String value) {
    return ResponseCookie.from(NAME, value)
        .httpOnly(true)
        .secure(secure)
        .sameSite("Strict")
        .path(PATH);
  }
}
