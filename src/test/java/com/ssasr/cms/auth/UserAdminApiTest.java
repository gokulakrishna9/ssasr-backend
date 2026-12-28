package com.ssasr.cms.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.testsupport.ApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;

/** User management for ADMINs (Requirement 4.7). */
class UserAdminApiTest extends ApiTest {

  private AppUser admin;
  private String adminToken;

  @BeforeEach
  void signedInAdmin() {
    admin = newUser("admin@example.org", Role.ADMIN);
    adminToken = accessTokenOf(admin);
  }

  private WebTestClient.ResponseSpec create(String token, Map<String, ?> body) {
    return web.post().uri("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON).bodyValue(body).exchange();
  }

  private WebTestClient.ResponseSpec patch(String token, Object id, Map<String, ?> body) {
    return web.patch().uri("/api/v1/admin/users/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON).bodyValue(body).exchange();
  }

  private JsonNode createOk(String email, String name, String role) {
    return create(adminToken, Map.of("email", email, "displayName", name, "role", role))
        .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  // ---- list ----

  @Test
  void listsUsersInPagesWithoutPasswordHashes() {
    for (int i = 1; i <= 4; i++) {
      newUser("user%d@example.org".formatted(i), Role.EDITOR);
    }
    JsonNode page = authed("GET", "/api/v1/admin/users?page=1&size=2", adminToken).exchange()
        .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
    assertThat(page.get("totalElements").asLong()).isEqualTo(5);
    assertThat(page.get("page").asInt()).isEqualTo(1);
    assertThat(page.get("size").asInt()).isEqualTo(2);
    assertThat(page.get("items")).hasSize(2);
    assertThat(page.toString()).doesNotContain("passwordHash").doesNotContain("password_hash").doesNotContain("$2a$");
    assertThat(page.get("items").get(0).get("createdAt").asString()).endsWith("Z");
  }

  @Test
  void rejectsBadPaging() {
    authed("GET", "/api/v1/admin/users?size=101", adminToken).exchange().expectStatus().isBadRequest();
    authed("GET", "/api/v1/admin/users?page=-1", adminToken).exchange().expectStatus().isBadRequest();
  }

  @Test
  void onlyAnAdminMayManageUsers() {
    String editor = accessTokenOf(newUser("editor@example.org", Role.EDITOR));
    authed("GET", "/api/v1/admin/users", editor).exchange().expectStatus().isForbidden();
    create(editor, Map.of("email", "x@example.org", "displayName", "X", "role", "EDITOR")).expectStatus().isForbidden();
    patch(editor, admin.getId(), Map.of("active", false)).expectStatus().isForbidden();
    assertThat(users.count().block()).isEqualTo(2);
  }

  // ---- create ----

  @Test
  void createsAUserWithAOneTimePasswordThatMustBeChanged() {
    var created = create(adminToken, Map.of("email", "New.Person@example.org", "displayName", " New Person ", "role", "EDITOR"))
        .expectStatus().isCreated().expectHeader().exists("Location").expectHeader().valueEquals("Cache-Control", "no-store")
        .expectBody(JsonNode.class).returnResult();
    JsonNode body = created.getResponseBody();

    String temporary = body.get("temporaryPassword").asString();
    assertThat(temporary).hasSize(16).matches("[A-Za-z0-9]+");
    assertThat(body.get("user").get("displayName").asString()).isEqualTo("New Person");
    assertThat(body.get("user").get("role").asString()).isEqualTo("EDITOR");
    assertThat(body.get("user").get("mustChangePassword").asBoolean()).isTrue();
    assertThat(created.getResponseHeaders().getLocation().getPath()).endsWith("/" + body.get("user").get("id").asLong());

    AppUser stored = users.findByEmail("new.person@example.org").block();
    assertThat(stored.getPasswordHash()).startsWith("$2").isNotEqualTo(temporary);

    JsonNode in = loginOk("new.person@example.org", temporary).getResponseBody();
    assertThat(in.get("mustChangePassword").asBoolean()).isTrue();
  }

  @Test
  void twoNewUsersGetDifferentPasswords() {
    String a = createOk("a@example.org", "A", "EDITOR").get("temporaryPassword").asString();
    String b = createOk("b@example.org", "B", "EDITOR").get("temporaryPassword").asString();
    assertThat(a).isNotEqualTo(b);
  }

  @Test
  void aDuplicateEmailIsRefusedIgnoringCase() {
    createOk("dup@example.org", "First", "EDITOR");
    create(adminToken, Map.of("email", "DUP@example.org", "displayName", "Second", "role", "EDITOR")).expectStatus().isEqualTo(409)
        .expectBody().jsonPath("$.detail").isEqualTo("A user with this email already exists.");
    assertThat(users.count().block()).isEqualTo(2);
  }

  @Test
  void createChecksItsFields() {
    for (Map<String, ?> bad : List.<Map<String, ?>>of(
        Map.of("email", "not-an-email", "displayName", "X", "role", "EDITOR"),
        Map.of("email", "", "displayName", "X", "role", "EDITOR"),
        Map.of("email", "x@example.org", "displayName", " ", "role", "EDITOR"),
        Map.of("email", "x@example.org", "displayName", "X"),
        Map.of("email", "x@example.org", "displayName", "X", "role", "OWNER"),
        Map.of("email", "x@example.org", "displayName", "n".repeat(101), "role", "EDITOR"))) {
      create(adminToken, bad).expectStatus().isBadRequest();
    }
    assertThat(users.count().block()).isEqualTo(1);
  }

  // ---- update ----

  @Test
  void changesTheRoleAndTheNameAndAuditsIt() {
    AppUser editor = newUser("promote@example.org", Role.EDITOR);
    patch(adminToken, editor.getId(), Map.of("role", "ADMIN", "displayName", "Promoted Person")).expectStatus().isOk()
        .expectBody().jsonPath("$.user.role").isEqualTo("ADMIN").jsonPath("$.user.displayName").isEqualTo("Promoted Person")
        .jsonPath("$.temporaryPassword").doesNotExist();

    AppUser stored = users.findById(editor.getId()).block();
    assertThat(stored.getRole()).isEqualTo(Role.ADMIN);
    assertThat(auditRows()).anySatisfy(row -> {
      assertThat(row.getAction()).isEqualTo(AuditActions.USER_UPDATE);
      assertThat(row.getUserId()).isEqualTo(admin.getId());
      assertThat(row.getEntityId()).isEqualTo(editor.getId());
      assertThat(row.getDetail()).contains("role EDITOR -> ADMIN").contains("name");
    });
  }

  @Test
  void deactivatingEndsTheirSessionsAndBlocksLogin() {
    AppUser editor = newUser("leaver@example.org", Role.EDITOR);
    String refreshToken = refreshCookie(loginOk("leaver@example.org", PASSWORD).getResponseHeaders()).getValue();

    patch(adminToken, editor.getId(), Map.of("active", false)).expectStatus().isOk().expectBody().jsonPath("$.user.active").isEqualTo(false);

    refresh(refreshToken).expectStatus().isUnauthorized();
    login("leaver@example.org", PASSWORD).expectStatus().isUnauthorized();
    assertThat(auditRows()).extracting(AuditLog::getAction).contains(AuditActions.USER_DEACTIVATE);

    patch(adminToken, editor.getId(), Map.of("active", true)).expectStatus().isOk();
    login("leaver@example.org", PASSWORD).expectStatus().isOk();
    assertThat(auditRows()).extracting(AuditLog::getAction).contains(AuditActions.USER_ACTIVATE);
  }

  @Test
  void resettingThePasswordGivesANewOneEndsSessionsAndClearsALock() {
    AppUser editor = newUser("forgot@example.org", Role.EDITOR);
    String refreshToken = refreshCookie(loginOk("forgot@example.org", PASSWORD).getResponseHeaders()).getValue();
    for (int i = 0; i < 5; i++) {
      login("forgot@example.org", "wrong-password-x");
    }
    login("forgot@example.org", PASSWORD).expectStatus().isEqualTo(429);

    JsonNode reset = patch(adminToken, editor.getId(), Map.of("resetPassword", true)).expectStatus().isOk()
        .expectBody(JsonNode.class).returnResult().getResponseBody();
    String temporary = reset.get("temporaryPassword").asString();
    assertThat(temporary).hasSize(16);
    assertThat(reset.get("user").get("mustChangePassword").asBoolean()).isTrue();
    assertThat(reset.get("user").get("lockedUntil").isNull()).isTrue();

    refresh(refreshToken).expectStatus().isUnauthorized();
    login("forgot@example.org", PASSWORD).expectStatus().isUnauthorized(); // the old password is gone
    JsonNode in = loginOk("forgot@example.org", temporary).getResponseBody();
    assertThat(in.get("mustChangePassword").asBoolean()).isTrue();
    assertThat(auditRows()).extracting(AuditLog::getAction).contains(AuditActions.PASSWORD_RESET);
  }

  @Test
  void theAuditTrailOfUserChangesHoldsNoPasswords() {
    JsonNode created = createOk("secretless@example.org", "Secretless", "EDITOR");
    String temporary = created.get("temporaryPassword").asString();
    long id = created.get("user").get("id").asLong();
    String reset = patch(adminToken, id, Map.of("resetPassword", true)).expectStatus().isOk()
        .expectBody(JsonNode.class).returnResult().getResponseBody().get("temporaryPassword").asString();

    for (AuditLog row : auditRows()) {
      String text = String.valueOf(row.getDetail());
      assertThat(text).doesNotContain(temporary).doesNotContain(reset).doesNotContain("secretless@example.org");
    }
    assertThat(auditRows()).extracting(AuditLog::getAction).contains(AuditActions.USER_CREATE, AuditActions.PASSWORD_RESET);
  }

  @Test
  void theLastActiveAdminCannotBeDemotedOrDeactivated() {
    patch(adminToken, admin.getId(), Map.of("role", "EDITOR")).expectStatus().isEqualTo(409)
        .expectBody().jsonPath("$.detail").isEqualTo("At least one active ADMIN must remain.");
    patch(adminToken, admin.getId(), Map.of("active", false)).expectStatus().isEqualTo(409);
    assertThat(users.findById(admin.getId()).block().getRole()).isEqualTo(Role.ADMIN);

    // A second admin makes it possible, and then the same guard protects the one that is left.
    AppUser second = newUser("second-admin@example.org", Role.ADMIN);
    patch(adminToken, second.getId(), Map.of("active", false)).expectStatus().isOk();
    patch(adminToken, admin.getId(), Map.of("active", false)).expectStatus().isEqualTo(409);
  }

  @Test
  void anAdminMayDemoteThemselvesWhenAnotherAdminRemains() {
    newUser("other-admin@example.org", Role.ADMIN);
    patch(adminToken, admin.getId(), Map.of("role", "EDITOR")).expectStatus().isOk();
  }

  @Test
  void anInactiveAdminDoesNotCountAsTheRemainingOne() {
    AppUser off = newUser("off-admin@example.org", Role.ADMIN);
    off.setActive(false);
    users.save(off).block();
    patch(adminToken, admin.getId(), Map.of("role", "EDITOR")).expectStatus().isEqualTo(409);
  }

  @Test
  void updateRejectsEmptyUnknownAndMalformedRequests() {
    AppUser editor = newUser("target@example.org", Role.EDITOR);
    patch(adminToken, editor.getId(), Map.of()).expectStatus().isBadRequest();
    patch(adminToken, 999_999, Map.of("active", false)).expectStatus().isNotFound();
    patch(adminToken, editor.getId(), Map.of("role", "OWNER")).expectStatus().isBadRequest();
    patch(adminToken, editor.getId(), Map.of("displayName", "")).expectStatus().isBadRequest();
    patch(adminToken, "not-a-number", Map.of("active", false)).expectStatus().isBadRequest();
    assertThat(users.findById(editor.getId()).block().getRole()).isEqualTo(Role.EDITOR);
  }
}
