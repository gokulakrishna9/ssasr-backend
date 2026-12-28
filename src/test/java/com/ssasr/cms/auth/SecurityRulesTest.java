package com.ssasr.cms.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JWSAlgorithm;
import com.ssasr.cms.common.WebBasicsTest;
import com.ssasr.cms.testsupport.TestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * The access rules of {@link SecurityConfig}, without a database: who gets 401, who gets 403, who is let in.
 * The tokens are built by hand so that every way a token can be wrong is covered.
 */
@WebBasicsTest
class SecurityRulesTest {

  private static final String ADMIN_AREA = "/api/v1/admin/test";
  private static final String USERS_AREA = "/api/v1/admin/users/probe";

  @Autowired WebTestClient web;

  private static TestTokens.Spec spec() {
    // The slice uses its own secret, not the one of the database tests.
    return TestTokens.token().secret(WebBasicsTest.SECRET);
  }

  private WebTestClient.ResponseSpec get(String uri, String token) {
    WebTestClient.RequestHeadersSpec<?> request = web.get().uri(uri);
    return (token == null ? request : request.header("Authorization", "Bearer " + token)).exchange();
  }

  private void assertUnauthorized(WebTestClient.ResponseSpec response) {
    response.expectStatus().isUnauthorized()
        .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .expectHeader().valueEquals("WWW-Authenticate", "Bearer")
        .expectBody().jsonPath("$.status").isEqualTo(401).jsonPath("$.correlationId").isNotEmpty();
  }

  // ---- 401: no valid token ----

  @Test
  void noTokenIs401InTheProblemFormat() {
    assertUnauthorized(get(ADMIN_AREA, null));
    assertUnauthorized(get(USERS_AREA, null));
  }

  @Test
  void aGarbageTokenIs401() {
    assertUnauthorized(get(ADMIN_AREA, "not.a.jwt"));
    assertUnauthorized(get(ADMIN_AREA, "garbage"));
  }

  @Test
  void anExpiredTokenIs401() {
    assertUnauthorized(get(ADMIN_AREA, spec().expiredMinutesAgo(10).signed()));
  }

  @Test
  void aTokenSignedWithAnotherSecretIs401() {
    assertUnauthorized(get(ADMIN_AREA, spec().secret("another-secret-that-is-also-long-enough-0123456789").signed()));
  }

  @Test
  void aTokenFromAnotherIssuerIs401() {
    assertUnauthorized(get(ADMIN_AREA, spec().issuer("someone-else").signed()));
  }

  @Test
  void aTokenWithAnotherAlgorithmIs401() {
    assertUnauthorized(get(ADMIN_AREA, spec().algorithm(JWSAlgorithm.HS512).signed()));
  }

  @Test
  void aTokenWithNoSignatureIs401() {
    assertUnauthorized(get(ADMIN_AREA, spec().unsigned()));
  }

  // ---- 403: valid token, not allowed ----

  @Test
  void anEditorMayUseTheAdminAreaButNotUserManagement() {
    String editor = spec().role("EDITOR").signed();
    get(ADMIN_AREA, editor).expectStatus().isOk();
    get(USERS_AREA, editor).expectStatus().isForbidden()
        .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .expectBody().jsonPath("$.detail").isEqualTo("You do not have permission to do this.")
        .jsonPath("$.code").doesNotExist();
  }

  @Test
  void anAdminMayUseBoth() {
    String admin = spec().role("ADMIN").signed();
    get(ADMIN_AREA, admin).expectStatus().isOk();
    get(USERS_AREA, admin).expectStatus().isOk();
  }

  @Test
  void aTokenWithAnUnknownRoleGetsNoAdminRights() {
    String odd = spec().role("OWNER").signed();
    get(USERS_AREA, odd).expectStatus().isForbidden();
  }

  @Test
  void whileAPasswordChangeIsPendingTheAdminAreaIsClosedWithAClearCode() {
    String pending = spec().role("ADMIN").passwordChange(true).signed();
    for (String uri : new String[] {ADMIN_AREA, USERS_AREA}) {
      get(uri, pending).expectStatus().isForbidden()
          .expectBody()
          .jsonPath("$.code").isEqualTo("PASSWORD_CHANGE_REQUIRED")
          .jsonPath("$.detail").isEqualTo("Change your password before you continue.");
    }
  }

  // ---- open areas ----

  @Test
  void openAreasNeedNoToken() {
    get("/api/v1/test/ok", null).expectStatus().isOk();
    get("/api/v1/auth/test", null).expectStatus().isOk();
  }

  @Test
  void aBadTokenIsRefusedEvenOnAnOpenPath() {
    // Spring checks any bearer token that is sent. The site never sends one to the public endpoints.
    assertUnauthorized(get("/api/v1/test/ok", "not.a.jwt"));
  }

  @Test
  void aValidTokenOnAnOpenPathIsFine() {
    get("/api/v1/test/ok", spec().signed()).expectStatus().isOk();
  }

  // ---- actuator ----

  @Test
  void healthIsOpenAndTheOtherActuatorEndpointsNeedAnAdmin() {
    // The slice has no Actuator, so an allowed request ends in 404; only 401 and 403 show the rule.
    int open = get("/actuator/health", null).returnResult(String.class).getStatus().value();
    assertThat(open).isNotIn(401, 403);

    assertUnauthorized(get("/actuator/metrics", null));
    get("/actuator/metrics", spec().role("EDITOR").signed()).expectStatus().isForbidden();
    int admin = get("/actuator/metrics", spec().role("ADMIN").signed()).returnResult(String.class).getStatus().value();
    assertThat(admin).isNotIn(401, 403);
  }
}
