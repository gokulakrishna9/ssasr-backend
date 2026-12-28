package com.ssasr.cms.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.testsupport.ApiTest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import tools.jackson.databind.JsonNode;

/** Login, refresh, logout, lock-out and password change through the HTTP API (Requirements 4.1 to 4.4, 4.9). */
class AuthApiTest extends ApiTest {

  private static final String ADMIN_AREA = "/api/v1/admin/test";

  // ---- login ----

  @Test
  void loginReturnsATokenTheUserAndAnHttpOnlyRefreshCookie() {
    AppUser editor = newUser("editor@example.org", Role.EDITOR);

    EntityExchangeResult<JsonNode> result = loginOk("editor@example.org", PASSWORD);
    JsonNode body = result.getResponseBody();

    assertThat(body.get("tokenType").asString()).isEqualTo("Bearer");
    assertThat(body.get("expiresIn").asLong()).isEqualTo(900);
    assertThat(body.get("mustChangePassword").asBoolean()).isFalse();
    assertThat(body.get("user").get("id").asLong()).isEqualTo(editor.getId());
    assertThat(body.get("user").get("email").asString()).isEqualTo("editor@example.org");
    assertThat(body.get("user").get("role").asString()).isEqualTo("EDITOR");
    assertThat(body.has("refreshToken")).as("the refresh token travels only in the cookie").isFalse();
    assertThat(body.get("user").has("passwordHash")).isFalse();

    ResponseCookie cookie = refreshCookie(result.getResponseHeaders());
    assertThat(cookie).isNotNull();
    assertThat(cookie.getValue()).hasSize(43); // 32 bytes, Base64URL, no padding
    assertThat(cookie.isHttpOnly()).isTrue();
    assertThat(cookie.isSecure()).isTrue();
    assertThat(cookie.getSameSite()).isEqualTo("Strict");
    assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");
    assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofDays(7));
    assertThat(result.getResponseHeaders().getCacheControl()).isEqualTo("no-store");
  }

  @Test
  void theAccessTokenCarriesTheRightClaimsAndWorks() throws Exception {
    AppUser editor = newUser("claims@example.org", Role.EDITOR);
    String token = loginOk("claims@example.org", PASSWORD).getResponseBody().get("accessToken").asString();

    JWTClaimsSet claims = SignedJWT.parse(token).getJWTClaimsSet();
    assertThat(claims.getSubject()).isEqualTo(String.valueOf(editor.getId()));
    assertThat(claims.getStringClaim("role")).isEqualTo("EDITOR");
    assertThat(claims.getIssuer()).isEqualTo("ssasr-backend");
    assertThat(claims.getJWTID()).isNotBlank();
    assertThat(claims.getClaim("pwd_change")).isNull();
    assertThat(Duration.between(claims.getIssueTime().toInstant(), claims.getExpirationTime().toInstant())).isEqualTo(Duration.ofMinutes(15));

    authed("GET", ADMIN_AREA, token).exchange().expectStatus().isOk();
  }

  @Test
  void aWrongPasswordAnUnknownEmailAndADeactivatedAccountAllLookTheSame() {
    newUser("known@example.org", Role.EDITOR);
    AppUser inactive = newUser("inactive@example.org", Role.EDITOR);
    inactive.setActive(false);
    users.save(inactive).block();

    List<JsonNode> answers = new ArrayList<>();
    for (String[] attempt : new String[][] {
        {"known@example.org", "wrong-password-123"}, {"nobody@example.org", PASSWORD}, {"inactive@example.org", PASSWORD}}) {
      answers.add(login(attempt[0], attempt[1]).expectStatus().isUnauthorized()
          .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
          .expectBody(JsonNode.class).returnResult().getResponseBody());
    }
    for (JsonNode answer : answers) {
      assertThat(answer.get("detail").asString()).isEqualTo("Email or password is incorrect.");
      assertThat(answer.get("title").asString()).isEqualTo(answers.get(0).get("title").asString());
      assertThat(answer.get("status").asInt()).isEqualTo(401);
    }
  }

  @Test
  void aFailedLoginSetsNoCookie() {
    newUser("nocookie@example.org", Role.EDITOR);
    var headers = login("nocookie@example.org", "wrong-password-123").expectStatus().isUnauthorized().returnResult(String.class).getResponseHeaders();
    assertThat(refreshCookie(headers)).isNull();
  }

  @Test
  void theEmailMatchIgnoresCaseAndSurroundingSpaces() {
    newUser("mixed@example.org", Role.EDITOR);
    login("  MIXED@Example.ORG ", PASSWORD).expectStatus().isOk();
  }

  @Test
  void blankFieldsAreRejectedWithTheFieldNames() {
    web.post().uri("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("email", "", "password", ""))
        .exchange().expectStatus().isBadRequest().expectBody()
        .jsonPath("$.errors[?(@.field=='email')]").exists()
        .jsonPath("$.errors[?(@.field=='password')]").exists();
  }

  // ---- lock-out ----

  @Test
  void fiveFailuresLockTheAccountForFifteenMinutes() {
    newUser("lock@example.org", Role.EDITOR);
    for (int i = 1; i <= 4; i++) {
      login("lock@example.org", "wrong-password-" + i).expectStatus().isUnauthorized();
    }
    // The fifth failure is the one that locks, and is answered with 429.
    login("lock@example.org", "wrong-password-5").expectStatus().isEqualTo(429)
        .expectHeader().valueEquals("Retry-After", "900")
        .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);

    AppUser locked = users.findByEmail("lock@example.org").block();
    assertThat(locked.getFailedLogins()).isEqualTo(5);
    assertThat(locked.getLockedUntil()).isNotNull();

    // While locked, even the right password is refused.
    login("lock@example.org", PASSWORD).expectStatus().isEqualTo(429);
    clock.advance(Duration.ofMinutes(14));
    login("lock@example.org", PASSWORD).expectStatus().isEqualTo(429).expectHeader().valueEquals("Retry-After", "60");

    clock.advance(Duration.ofMinutes(2));
    login("lock@example.org", PASSWORD).expectStatus().isOk();
    AppUser unlocked = users.findByEmail("lock@example.org").block();
    assertThat(unlocked.getFailedLogins()).isZero();
    assertThat(unlocked.getLockedUntil()).isNull();
  }

  @Test
  void anEmailWithNoAccountIsLockedTheSameWayAndLeaksNothing() {
    for (int i = 1; i <= 4; i++) {
      login("ghost@example.org", "wrong-password-" + i).expectStatus().isUnauthorized();
    }
    login("ghost@example.org", "wrong-password-5").expectStatus().isEqualTo(429).expectHeader().valueEquals("Retry-After", "900");
    login("ghost@example.org", PASSWORD).expectStatus().isEqualTo(429);

    clock.advance(Duration.ofMinutes(16));
    login("ghost@example.org", "wrong-password-6").expectStatus().isUnauthorized();
  }

  @Test
  void aSuccessfulLoginStartsTheCountAgain() {
    newUser("reset@example.org", Role.EDITOR);
    for (int i = 0; i < 4; i++) {
      login("reset@example.org", "wrong-password-x").expectStatus().isUnauthorized();
    }
    login("reset@example.org", PASSWORD).expectStatus().isOk();
    assertThat(users.findByEmail("reset@example.org").block().getFailedLogins()).isZero();
    for (int i = 0; i < 4; i++) {
      login("reset@example.org", "wrong-password-x").expectStatus().isUnauthorized();
    }
    login("reset@example.org", PASSWORD).expectStatus().isOk();
  }

  @Test
  void theLockBelongsToOneEmail() {
    newUser("a@example.org", Role.EDITOR);
    newUser("b@example.org", Role.EDITOR);
    for (int i = 0; i < 5; i++) {
      login("a@example.org", "wrong-password-x");
    }
    login("a@example.org", PASSWORD).expectStatus().isEqualTo(429);
    login("b@example.org", PASSWORD).expectStatus().isOk();
  }

  // ---- refresh ----

  @Test
  void aRefreshTokenWorksOnceAndTheNextOneTakesItsPlace() {
    newUser("rotate@example.org", Role.EDITOR);
    ResponseCookie first = refreshCookie(loginOk("rotate@example.org", PASSWORD).getResponseHeaders());

    EntityExchangeResult<JsonNode> second = refresh(first.getValue()).expectStatus().isOk().expectBody(JsonNode.class).returnResult();
    ResponseCookie next = refreshCookie(second.getResponseHeaders());
    assertThat(next.getValue()).isNotEqualTo(first.getValue());
    assertThat(second.getResponseBody().get("accessToken").asString()).isNotBlank();
    assertThat(second.getResponseBody().get("user").get("email").asString()).isEqualTo("rotate@example.org");
    assertThat(second.getResponseHeaders().getCacheControl()).isEqualTo("no-store");

    refresh(next.getValue()).expectStatus().isOk();
  }

  @Test
  void usingATokenTwiceEndsEverySessionOfTheUser() {
    AppUser user = newUser("reuse@example.org", Role.EDITOR);
    newUser("bystander@example.org", Role.EDITOR);
    ResponseCookie first = refreshCookie(loginOk("reuse@example.org", PASSWORD).getResponseHeaders());
    ResponseCookie bystander = refreshCookie(loginOk("bystander@example.org", PASSWORD).getResponseHeaders());

    ResponseCookie second = refreshCookie(refresh(first.getValue()).expectStatus().isOk().returnResult(String.class).getResponseHeaders());

    refresh(first.getValue()).expectStatus().isUnauthorized(); // used again: a sign that it was copied
    refresh(second.getValue()).expectStatus().isUnauthorized(); // the newer token is gone too
    refresh(bystander.getValue()).expectStatus().isOk(); // other users are not affected

    assertThat(auditRows()).anySatisfy(row -> {
      assertThat(row.getAction()).isEqualTo(AuditActions.TOKEN_REUSE);
      assertThat(row.getUserId()).isEqualTo(user.getId());
    });
  }

  @Test
  void missingUnknownAndMalformedCookiesAreRejected() {
    refresh(null).expectStatus().isUnauthorized();
    refresh("").expectStatus().isUnauthorized();
    refresh("garbage").expectStatus().isUnauthorized();
    refresh("A".repeat(43)).expectStatus().isUnauthorized();
    assertThat(refreshCookie(refresh("garbage").expectStatus().isUnauthorized().returnResult(String.class).getResponseHeaders())).isNull();
  }

  @Test
  void anExpiredRefreshTokenIsRejectedWithoutEndingOtherSessions() {
    newUser("expire@example.org", Role.EDITOR);
    ResponseCookie old = refreshCookie(loginOk("expire@example.org", PASSWORD).getResponseHeaders());
    clock.advance(Duration.ofDays(7).plusMinutes(1));
    ResponseCookie fresh = refreshCookie(loginOk("expire@example.org", PASSWORD).getResponseHeaders());

    refresh(old.getValue()).expectStatus().isUnauthorized();
    refresh(fresh.getValue()).expectStatus().isOk();
    assertThat(auditRows()).noneMatch(row -> row.getAction().equals(AuditActions.TOKEN_REUSE));
  }

  @Test
  void aDeactivatedUserCannotRefresh() {
    AppUser user = newUser("off@example.org", Role.EDITOR);
    ResponseCookie cookie = refreshCookie(loginOk("off@example.org", PASSWORD).getResponseHeaders());
    user.setActive(false);
    users.save(user).block();
    refresh(cookie.getValue()).expectStatus().isUnauthorized();
  }

  @Test
  void aRefreshReadsTheCurrentRoleFromTheDatabase() throws Exception {
    AppUser user = newUser("promoted@example.org", Role.EDITOR);
    ResponseCookie cookie = refreshCookie(loginOk("promoted@example.org", PASSWORD).getResponseHeaders());
    user.setRole(Role.ADMIN);
    users.save(user).block();

    String token = refresh(cookie.getValue()).expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody().get("accessToken").asString();
    assertThat(SignedJWT.parse(token).getJWTClaimsSet().getStringClaim("role")).isEqualTo("ADMIN");
  }

  @Test
  void onlyOneOfSeveralParallelRefreshesWithTheSameTokenSucceeds() throws Exception {
    newUser("race@example.org", Role.EDITOR);
    String token = refreshCookie(loginOk("race@example.org", PASSWORD).getResponseHeaders()).getValue();

    int callers = 6;
    ExecutorService pool = Executors.newFixedThreadPool(callers);
    CountDownLatch go = new CountDownLatch(1);
    List<Future<Integer>> results = new ArrayList<>();
    for (int i = 0; i < callers; i++) {
      results.add(pool.submit(() -> {
        go.await();
        return refresh(token).returnResult(String.class).getStatus().value();
      }));
    }
    go.countDown();
    List<Integer> statuses = new ArrayList<>();
    for (Future<Integer> f : results) {
      statuses.add(f.get());
    }
    pool.shutdown();

    assertThat(statuses.stream().filter(s -> s == 200).count()).as("statuses %s", statuses).isEqualTo(1);
    assertThat(statuses.stream().filter(s -> s == 401).count()).isEqualTo(callers - 1);
  }

  // ---- logout ----

  @Test
  void logoutRevokesTheTokenAndClearsTheCookie() {
    newUser("bye@example.org", Role.EDITOR);
    ResponseCookie cookie = refreshCookie(loginOk("bye@example.org", PASSWORD).getResponseHeaders());

    var headers = web.post().uri("/api/v1/auth/logout").cookie(RefreshCookies.NAME, cookie.getValue())
        .exchange().expectStatus().isNoContent().returnResult(Void.class).getResponseHeaders();
    ResponseCookie cleared = refreshCookie(headers);
    assertThat(cleared.getMaxAge()).isZero();
    assertThat(cleared.getValue()).isEmpty();
    assertThat(cleared.getPath()).isEqualTo("/api/v1/auth");

    refresh(cookie.getValue()).expectStatus().isUnauthorized();
  }

  @Test
  void logoutNeverFails() {
    web.post().uri("/api/v1/auth/logout").exchange().expectStatus().isNoContent();
    web.post().uri("/api/v1/auth/logout").cookie(RefreshCookies.NAME, "garbage").exchange().expectStatus().isNoContent();
  }

  // ---- access tokens ----

  @Test
  void anExpiredAccessTokenIsRejected() {
    AppUser user = newUser("old@example.org", Role.EDITOR);
    clock.set(Instant.now().minus(Duration.ofHours(1)));
    String token = accessTokenOf(user);
    clock.set(Instant.now());
    authed("GET", ADMIN_AREA, token).exchange().expectStatus().isUnauthorized();
  }

  @Test
  void theAdminAreaNeedsATokenAndUserManagementNeedsAnAdmin() {
    AppUser editor = newUser("ed@example.org", Role.EDITOR);
    AppUser admin = newUser("ad@example.org", Role.ADMIN);

    authed("GET", ADMIN_AREA, null).exchange().expectStatus().isUnauthorized();
    authed("GET", "/api/v1/admin/users", null).exchange().expectStatus().isUnauthorized();
    authed("GET", "/api/v1/admin/users", accessTokenOf(editor)).exchange().expectStatus().isForbidden();
    authed("GET", "/api/v1/admin/users", accessTokenOf(admin)).exchange().expectStatus().isOk();
  }

  // ---- forced password change ----

  @Test
  void whileAPasswordChangeIsRequiredOnlyChangePasswordAndLogoutWork() {
    newUser("first@example.org", "temporary-pass-123", Role.ADMIN, true);

    EntityExchangeResult<JsonNode> in = loginOk("first@example.org", "temporary-pass-123");
    assertThat(in.getResponseBody().get("mustChangePassword").asBoolean()).isTrue();
    String pending = in.getResponseBody().get("accessToken").asString();
    ResponseCookie pendingCookie = refreshCookie(in.getResponseHeaders());

    authed("GET", ADMIN_AREA, pending).exchange().expectStatus().isForbidden()
        .expectBody().jsonPath("$.code").isEqualTo("PASSWORD_CHANGE_REQUIRED");
    authed("GET", "/api/v1/admin/users", pending).exchange().expectStatus().isForbidden()
        .expectBody().jsonPath("$.code").isEqualTo("PASSWORD_CHANGE_REQUIRED");

    EntityExchangeResult<JsonNode> changed = web.post().uri("/api/v1/auth/change-password").header(HttpHeaders.AUTHORIZATION, "Bearer " + pending)
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(Map.of("currentPassword", "temporary-pass-123", "newPassword", "a-much-better-password"))
        .exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult();
    assertThat(changed.getResponseBody().get("mustChangePassword").asBoolean()).isFalse();
    String open = changed.getResponseBody().get("accessToken").asString();

    authed("GET", ADMIN_AREA, open).exchange().expectStatus().isOk();
    authed("GET", "/api/v1/admin/users", open).exchange().expectStatus().isOk();

    login("first@example.org", "temporary-pass-123").expectStatus().isUnauthorized();
    login("first@example.org", "a-much-better-password").expectStatus().isOk();
    // The session from before the change was ended by the change. Check the new one first: presenting the old
    // (revoked) token counts as reuse and, by design, ends every session of the user.
    refresh(refreshCookie(changed.getResponseHeaders()).getValue()).expectStatus().isOk();
    refresh(pendingCookie.getValue()).expectStatus().isUnauthorized();
  }

  @Test
  void changePasswordNeedsSignInAndChecksEveryRule() {
    AppUser user = newUser("rules@example.org", Role.EDITOR);
    String token = accessTokenOf(user);

    web.post().uri("/api/v1/auth/change-password").contentType(MediaType.APPLICATION_JSON)
        .bodyValue(Map.of("currentPassword", PASSWORD, "newPassword", "a-much-better-password")).exchange().expectStatus().isUnauthorized();

    record Case(String current, String next, String field) {}
    for (Case c : List.of(
        new Case("not-the-current-password", "a-much-better-password", "currentPassword"),
        new Case(PASSWORD, "short", "newPassword"),
        new Case(PASSWORD, "elevenchars", "newPassword"),
        new Case(PASSWORD, PASSWORD, "newPassword"),
        new Case(PASSWORD, "x".repeat(73), "newPassword"),
        new Case(PASSWORD, "\u00e9".repeat(37), "newPassword")) /* 37 two-byte characters = 74 bytes */) {
      web.post().uri("/api/v1/auth/change-password").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
          .bodyValue(Map.of("currentPassword", c.current(), "newPassword", c.next()))
          .exchange().expectStatus().isBadRequest().expectBody()
          .jsonPath("$.errors[0].field").isEqualTo(c.field());
    }
    login("rules@example.org", PASSWORD).expectStatus().isOk(); // nothing changed

    web.post().uri("/api/v1/auth/change-password").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
        .bodyValue(Map.of("currentPassword", PASSWORD, "newPassword", "x".repeat(72))).exchange().expectStatus().isOk();
  }

  // ---- audit ----

  @Test
  void theAuditTrailRecordsSessionEventsWithoutSecrets() {
    AppUser user = newUser("audit@example.org", Role.EDITOR);
    login("audit@example.org", "wrong-password-xyz").expectStatus().isUnauthorized();
    login("nobody-here@example.org", "wrong-password-xyz").expectStatus().isUnauthorized();
    EntityExchangeResult<JsonNode> in = loginOk("audit@example.org", PASSWORD);
    String access = in.getResponseBody().get("accessToken").asString();
    String refresh = refreshCookie(in.getResponseHeaders()).getValue();

    List<AuditLog> rows = auditRows();
    assertThat(rows).extracting(AuditLog::getAction).containsExactly(AuditActions.LOGIN_FAILED, AuditActions.LOGIN_FAILED, AuditActions.LOGIN);
    assertThat(rows.get(0).getUserId()).isEqualTo(user.getId());
    assertThat(rows.get(0).getDetail()).startsWith("a***@example.org").contains("wrong password");
    assertThat(rows.get(1).getUserId()).as("an unknown email has no user").isNull();
    assertThat(rows.get(1).getDetail()).contains("n***@example.org").contains("unknown email");
    assertThat(rows.get(2).getUserId()).isEqualTo(user.getId());

    for (AuditLog row : rows) {
      String text = String.valueOf(row.getDetail());
      assertThat(text).doesNotContain(PASSWORD).doesNotContain("wrong-password-xyz").doesNotContain(access).doesNotContain(refresh);
      assertThat(text).doesNotContain("audit@example.org");
    }
  }

  @Test
  void aLockIsAuditedAndPasswordChangesToo() {
    AppUser user = newUser("trail@example.org", Role.EDITOR);
    for (int i = 0; i < 5; i++) {
      login("trail@example.org", "wrong-password-x");
    }
    assertThat(auditRows().get(4).getDetail()).contains("locked for 15 minutes");

    clock.advance(Duration.ofMinutes(16));
    String token = accessTokenOf(user);
    web.post().uri("/api/v1/auth/change-password").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
        .bodyValue(Map.of("currentPassword", PASSWORD, "newPassword", "a-much-better-password")).exchange().expectStatus().isOk();
    assertThat(auditRows()).extracting(AuditLog::getAction).contains(AuditActions.PASSWORD_CHANGE);
  }
}
