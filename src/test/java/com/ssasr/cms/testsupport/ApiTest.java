package com.ssasr.cms.testsupport;

import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.audit.AuditLogRepository;
import com.ssasr.cms.auth.AppUser;
import com.ssasr.cms.auth.AppUserRepository;
import com.ssasr.cms.auth.JwtService;
import com.ssasr.cms.auth.PasswordService;
import com.ssasr.cms.auth.RefreshCookies;
import com.ssasr.cms.auth.RefreshTokenRepository;
import com.ssasr.cms.auth.Role;
import com.ssasr.cms.common.time.Times;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;

/** Helpers for tests that call the HTTP API of the whole application against the real database. */
public abstract class ApiTest extends MySqlIntegrationTest {

  public static final String PASSWORD = "correct-horse-battery";

  @Autowired WebTestClient injectedClient;
  @Autowired protected AppUserRepository users;
  @Autowired protected RefreshTokenRepository refreshTokens;
  @Autowired protected AuditLogRepository auditLog;
  @Autowired protected PasswordService passwords;
  @Autowired protected JwtService jwt;
  @Autowired protected MutableClock clock;

  /** The client uses an absolute base URL, as every real request has a host. */
  protected WebTestClient web;

  @BeforeEach
  void resetClockAndClient() {
    clock.set(Instant.now());
    web = injectedClient.mutate().baseUrl("http://localhost").build();
  }

  // ---- users ----

  protected AppUser newUser(String email, Role role) {
    return newUser(email, PASSWORD, role, false);
  }

  protected AppUser newUser(String email, String password, Role role, boolean mustChangePassword) {
    AppUser u = Fixtures.user(email);
    u.setRole(role);
    u.setPasswordHash(passwords.encode(password).block());
    u.setMustChangePassword(mustChangePassword);
    u.setCreatedAt(Times.now(clock));
    return users.save(u).block();
  }

  // ---- calls ----

  protected WebTestClient.ResponseSpec login(String email, String password) {
    return web.post().uri("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
        .bodyValue(Map.of("email", email, "password", password)).exchange();
  }

  /** Signs in and returns the parsed response with the Set-Cookie header available. */
  protected EntityExchangeResult<JsonNode> loginOk(String email, String password) {
    return login(email, password).expectStatus().isOk().expectBody(JsonNode.class).returnResult();
  }

  protected String accessTokenOf(AppUser user) {
    return jwt.createAccessToken(user);
  }

  protected WebTestClient.ResponseSpec refresh(String refreshToken) {
    WebTestClient.RequestBodySpec request = web.post().uri("/api/v1/auth/refresh");
    if (refreshToken != null) {
      // .cookie(), not a Cookie header: the mock transport only fills the server-side cookies from this.
      request.cookie(RefreshCookies.NAME, refreshToken);
    }
    return request.exchange();
  }

  protected WebTestClient.RequestHeadersSpec<?> authed(String method, String uri, String accessToken) {
    WebTestClient.RequestHeadersSpec<?> spec = switch (method) {
      case "GET" -> web.get().uri(uri);
      case "DELETE" -> web.delete().uri(uri);
      default -> throw new IllegalArgumentException(method);
    };
    return accessToken == null ? spec : spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
  }

  // ---- reading responses ----

  /** The refresh-token cookie of a response, or null. */
  protected static ResponseCookie refreshCookie(HttpHeaders headers) {
    List<String> all = headers.get(HttpHeaders.SET_COOKIE);
    if (all == null) {
      return null;
    }
    for (String header : all) {
      if (header.startsWith(RefreshCookies.NAME + "=")) {
        String[] parts = header.split(";\\s*");
        String value = parts[0].substring((RefreshCookies.NAME + "=").length());
        ResponseCookie.ResponseCookieBuilder b = ResponseCookie.from(RefreshCookies.NAME, value);
        for (int i = 1; i < parts.length; i++) {
          String part = parts[i];
          String lower = part.toLowerCase();
          if (lower.equals("httponly")) b.httpOnly(true);
          else if (lower.equals("secure")) b.secure(true);
          else if (lower.startsWith("samesite=")) b.sameSite(part.substring(9));
          else if (lower.startsWith("path=")) b.path(part.substring(5));
          else if (lower.startsWith("max-age=")) b.maxAge(Long.parseLong(part.substring(8)));
        }
        return b.build();
      }
    }
    return null;
  }

  protected List<AuditLog> auditRows() {
    return auditLog.findAll().collectList().block().stream()
        .sorted(java.util.Comparator.comparing(AuditLog::getId)).toList();
  }
}
