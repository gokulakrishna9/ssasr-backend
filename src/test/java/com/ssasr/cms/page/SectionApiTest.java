package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.media.Media;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.Json;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Requirement 6.1, 6.6, 6.8 and 7: sections of a tab. */
class SectionApiTest extends ContentApiTest {
  private long pageId;
  private long tabId;

  @BeforeEach
  void aPageWithATab() {
    pageId = createPage("/sections");
    tabId = firstTabId(pageId);
  }

  private String sections() {
    return "/api/v1/admin/tabs/" + tabId + "/sections";
  }

  private static Map<String, Object> updateBody(long version, String heading, JsonNode body, boolean visible) {
    Map<String, Object> request = new HashMap<>();
    request.put("version", version);
    request.put("heading", heading);
    request.put("body", body);
    request.put("visible", visible);
    return request;
  }

  private static List<Long> ids(JsonNode array) {
    return StreamSupport.stream(array.spliterator(), false).map(n -> n.get("id").asLong()).toList();
  }

  private static List<Integer> orders(JsonNode array) {
    return StreamSupport.stream(array.spliterator(), false).map(n -> n.get("sortOrder").asInt()).toList();
  }

  // ---- create ----

  @Test
  void createsASectionAndStoresTheValidatedBody() {
    clock.advance(Duration.ofMinutes(1));
    Map<String, Object> request = new HashMap<>();
    request.put("heading", "  Introduction  ");
    request.put("body", Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'Hello','marks':[{'type':'bold'}]}]}]}"));
    var response = send("POST", sections(), editor, request).expectStatus().isCreated().expectBody(JsonNode.class).returnResult();
    JsonNode section = response.getResponseBody().get("section");
    long id = section.get("id").asLong();
    assertThat(response.getResponseHeaders().getFirst("Location")).isEqualTo("/api/v1/admin/sections/" + id);
    assertThat(section.get("heading").asString()).isEqualTo("Introduction");
    assertThat(section.get("placement").asString()).isEqualTo("TOP");
    assertThat(section.get("sortOrder").asInt()).isEqualTo(10);
    assertThat(section.get("visible").asBoolean()).isTrue();
    assertThat(section.get("version").asLong()).isZero();
    assertThat(section.get("body").get("content").get(0).get("content").get(0).get("text").asString()).isEqualTo("Hello");
    assertThat(response.getResponseBody().get("warnings")).isEmpty();
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC.plusMinutes(1));

    PageSection stored = sectionRepo.findById(id).block();
    assertThat(stored.getBody()).isEqualTo(Json.parse(stored.getBody()).toString()); // the compact re-serialised form
    assertThat(stored.getUpdatedBy()).isEqualTo(editorId);
    AuditLog audit = auditFor(AuditActions.SECTION).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.CREATE);
    assertThat(audit.getDetail()).isEqualTo("tab %d TOP".formatted(tabId));
    assertThat(audit.getDetail()).doesNotContain("Hello");
  }

  @Test
  void numbersSectionsPerPlacement() {
    long a = createSectionId(tabId, "A");
    long b = createSectionId(tabId, "B");
    Map<String, Object> bottom = new HashMap<>();
    bottom.put("placement", "BOTTOM");
    bottom.put("body", doc("Bottom"));
    JsonNode c = json(send("POST", sections(), editor, bottom), 201).get("section");
    assertThat(sectionRepo.findById(a).block().getSortOrder()).isEqualTo(10);
    assertThat(sectionRepo.findById(b).block().getSortOrder()).isEqualTo(20);
    assertThat(c.get("sortOrder").asInt()).isEqualTo(10);
    assertThat(c.get("placement").asString()).isEqualTo("BOTTOM");
  }

  @Test
  void recordsTheImagesASectionUses() {
    Media one = saveMedia("1".repeat(32) + ".png", "One");
    Media two = saveMedia("2".repeat(32) + ".png", "Two");
    JsonNode body = Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'image','attrs':{'mediaId':" + one.getId()
        + "}},{'type':'image','attrs':{'mediaId':" + two.getId() + "}},{'type':'image','attrs':{'mediaId':" + one.getId() + "}}]}]}");
    long id = createSection(tabId, "Pictures", body).get("section").get("id").asLong();
    assertThat(usageRepo.mediaIdsOfSection(id).collectList().block()).containsExactly(one.getId(), two.getId());
    assertThat(usageRepo.isUsed(one.getId()).block()).isTrue();
  }

  @Test
  void rejectsAnInvalidBodyAndStoresNothing() {
    for (String bad : List.of(
        "{'type':'doc','content':[{'type':'script'}]}",
        "{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'javascript:alert(1)'}}]}]}]}",
        "{'type':'doc','content':[{'type':'paragraph','content':[{'type':'image','attrs':{'src':'https://evil.test/x.png'}}]}]}",
        "{'type':'doc','content':[{'type':'heading','attrs':{'level':1},'content':[{'type':'text','text':'x'}]}]}",
        "{'type':'paragraph'}",
        "'just text'",
        "[]")) {
      Map<String, Object> request = new HashMap<>();
      request.put("body", Json.of(bad));
      JsonNode problem = json(send("POST", sections(), editor, request), 400);
      assertThat(problem.get("errors")).isNotEmpty();
    }
    assertThat(sectionRepo.count().block()).isZero();
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC);
  }

  @Test
  void namesTheFailingPathOfTheBody() {
    Map<String, Object> request = new HashMap<>();
    request.put("body", Json.of("{'type':'doc','content':[{'type':'paragraph'},{'type':'paragraph','content':[{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'data:text/html,x'}}]}]}]}"));
    JsonNode problem = json(send("POST", sections(), editor, request), 400);
    assertThat(problem.get("errors").get(0).get("field").asString()).isEqualTo("body/content/1/content/0/marks/0/attrs/href");
  }

  @Test
  void rejectsAnImageThatDoesNotExist() {
    Map<String, Object> request = new HashMap<>();
    request.put("body", docWithImage(424_242));
    json(send("POST", sections(), editor, request), 400);
    assertThat(sectionRepo.count().block()).isZero();
  }

  @Test
  void rejectsAMissingBodyAndALongHeading() {
    json(send("POST", sections(), editor, Map.of("heading", "x")), 400);
    Map<String, Object> request = new HashMap<>();
    request.put("heading", "h".repeat(201));
    request.put("body", doc("x"));
    json(send("POST", sections(), editor, request), 400);
    Map<String, Object> badPlacement = new HashMap<>();
    badPlacement.put("placement", "MIDDLE");
    badPlacement.put("body", doc("x"));
    json(send("POST", sections(), editor, badPlacement), 400);
  }

  @Test
  void aBodyOver200KbIsRefused() {
    Map<String, Object> request = new HashMap<>();
    request.put("body", doc("x".repeat(205 * 1024)));
    send("POST", sections(), editor, request).expectStatus().is4xxClientError(); // 400 by the size rule, or 413 by the codec limit
    assertThat(sectionRepo.count().block()).isZero();
  }

  @Test
  void aTabHasAtMost50Sections() {
    for (int i = 1; i <= 50; i++) {
      sectionRepo.save(Fixtures.section(tabId, i * 10)).block();
    }
    Map<String, Object> request = new HashMap<>();
    request.put("body", doc("one too many"));
    json(send("POST", sections(), editor, request), 409);
    assertThat(sectionRepo.countByTabId(tabId).block()).isEqualTo(50);
  }

  @Test
  void aMissingTabIsNotFound() {
    Map<String, Object> request = new HashMap<>();
    request.put("body", doc("x"));
    send("POST", "/api/v1/admin/tabs/999999/sections", editor, request).expectStatus().isNotFound();
  }

  @Test
  void aSectionWithAClaimTermIsSavedWithAWarning() {
    JsonNode saved = createSection(tabId, "Overview", doc("This is a commercial product."));
    assertThat(saved.get("warnings")).hasSize(1);
    assertThat(saved.get("warnings").get(0).get("term").asString()).isEqualTo("commercial");
    assertThat(saved.get("warnings").get(0).get("field").asString()).isEqualTo("body");
    assertThat(sectionRepo.count().block()).isEqualTo(1);
  }

  // ---- update ----

  @Test
  void updatesASectionAndRaisesTheVersion() {
    long id = createSectionId(tabId, "Old");
    clock.advance(Duration.ofMinutes(2));
    JsonNode saved = json(send("PUT", "/api/v1/admin/sections/" + id, editor, updateBody(0, "New", doc("Changed"), false)), 200).get("section");
    assertThat(saved.get("heading").asString()).isEqualTo("New");
    assertThat(saved.get("visible").asBoolean()).isFalse();
    assertThat(saved.get("version").asLong()).isEqualTo(1);
    assertThat(saved.get("body").get("content").get(0).get("content").get(0).get("text").asString()).isEqualTo("Changed");
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC.plusMinutes(2));
    AuditLog audit = auditFor(AuditActions.SECTION).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.UPDATE);
    assertThat(audit.getDetail()).isEqualTo("changed heading, body, visible");
  }

  @Test
  void aSaveWithNoChangeDoesNotTouchAnything() {
    long id = createSectionId(tabId, "Same");
    clock.advance(Duration.ofMinutes(2));
    JsonNode saved = json(send("PUT", "/api/v1/admin/sections/" + id, editor, updateBody(0, "Same", doc("Text"), true)), 200).get("section");
    assertThat(saved.get("version").asLong()).isZero();
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC);
  }

  @Test
  void rewritesTheImageRowsOnEachSave() {
    Media one = saveMedia("3".repeat(32) + ".png", "One");
    Media two = saveMedia("4".repeat(32) + ".png", "Two");
    long id = createSection(tabId, "P", docWithImage(one.getId())).get("section").get("id").asLong();
    assertThat(usageRepo.mediaIdsOfSection(id).collectList().block()).containsExactly(one.getId());

    json(send("PUT", "/api/v1/admin/sections/" + id, editor, updateBody(0, "P", docWithImage(two.getId()), true)), 200);
    assertThat(usageRepo.mediaIdsOfSection(id).collectList().block()).containsExactly(two.getId());
    assertThat(usageRepo.isUsed(one.getId()).block()).isFalse();

    json(send("PUT", "/api/v1/admin/sections/" + id, editor, updateBody(1, "P", doc("No image"), true)), 200);
    assertThat(usageRepo.mediaIdsOfSection(id).collectList().block()).isEmpty();
  }

  @Test
  void aFailedSaveLeavesTheOldBodyAndImages() {
    Media one = saveMedia("5".repeat(32) + ".png", "One");
    long id = createSection(tabId, "P", docWithImage(one.getId())).get("section").get("id").asLong();
    String before = sectionRepo.findById(id).block().getBody();
    clock.advance(Duration.ofMinutes(2));
    json(send("PUT", "/api/v1/admin/sections/" + id, editor,
        updateBody(0, "P", Json.of("{'type':'doc','content':[{'type':'iframe'}]}"), true)), 400);
    assertThat(sectionRepo.findById(id).block().getBody()).isEqualTo(before);
    assertThat(usageRepo.mediaIdsOfSection(id).collectList().block()).containsExactly(one.getId());
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC);
  }

  @Test
  void aStaleVersionIsAConflictAndOverwritesNothing() {
    long id = createSectionId(tabId, "Start");
    json(send("PUT", "/api/v1/admin/sections/" + id, editor, updateBody(0, "First", doc("First"), true)), 200);
    send("PUT", "/api/v1/admin/sections/" + id, editor, updateBody(0, "Second", doc("Second"), true)).expectStatus().isEqualTo(409);
    assertThat(sectionRepo.findById(id).block().getHeading()).isEqualTo("First");
  }

  @Test
  void twoEditorsOnDifferentSectionsDoNotConflict() {
    long a = createSectionId(tabId, "A");
    long b = createSectionId(tabId, "B");
    json(send("PUT", "/api/v1/admin/sections/" + a, editor, updateBody(0, "A changed", doc("A"), true)), 200);
    json(send("PUT", "/api/v1/admin/sections/" + b, admin, updateBody(0, "B changed", doc("B"), true)), 200);
    assertThat(sectionRepo.findById(a).block().getHeading()).isEqualTo("A changed");
    assertThat(sectionRepo.findById(b).block().getHeading()).isEqualTo("B changed");
  }

  @Test
  void movesASectionToTheEndOfAnotherPlacement() {
    long a = createSectionId(tabId, "A");
    Map<String, Object> bottom = new HashMap<>();
    bottom.put("placement", "BOTTOM");
    bottom.put("body", doc("Bottom"));
    json(send("POST", sections(), editor, bottom), 201);

    Map<String, Object> move = updateBody(0, "A", doc("Text"), true);
    move.put("placement", "BOTTOM");
    JsonNode saved = json(send("PUT", "/api/v1/admin/sections/" + a, editor, move), 200).get("section");
    assertThat(saved.get("placement").asString()).isEqualTo("BOTTOM");
    assertThat(saved.get("sortOrder").asInt()).isEqualTo(20);
    assertThat(auditFor(AuditActions.SECTION).getLast().getDetail()).isEqualTo("changed placement");
  }

  @Test
  void rejectsBadSectionUpdates() {
    long id = createSectionId(tabId, "A");
    Map<String, Object> noVersion = updateBody(0, "A", doc("x"), true);
    noVersion.remove("version");
    json(send("PUT", "/api/v1/admin/sections/" + id, editor, noVersion), 400);
    Map<String, Object> noVisible = updateBody(0, "A", doc("x"), true);
    noVisible.remove("visible");
    json(send("PUT", "/api/v1/admin/sections/" + id, editor, noVisible), 400);
    json(send("PUT", "/api/v1/admin/sections/" + id, editor, updateBody(0, "h".repeat(201), doc("x"), true)), 400);
    send("PUT", "/api/v1/admin/sections/999999", editor, updateBody(0, "A", doc("x"), true)).expectStatus().isNotFound();
  }

  // ---- order ----

  @Test
  void reordersOnePlacementAndRenumbersIt() {
    long a = createSectionId(tabId, "A");
    long b = createSectionId(tabId, "B");
    long c = createSectionId(tabId, "C");
    Map<String, Object> bottom = new HashMap<>();
    bottom.put("placement", "BOTTOM");
    bottom.put("body", doc("Bottom"));
    long d = json(send("POST", sections(), editor, bottom), 201).get("section").get("id").asLong();
    clock.advance(Duration.ofMinutes(3));

    JsonNode result = json(send("PUT", sections() + "/order", editor, Map.of("placement", "TOP", "ids", List.of(c, a, b))), 200);
    assertThat(ids(result)).containsExactly(c, a, b);
    assertThat(orders(result)).containsExactly(10, 20, 30);
    assertThat(sectionRepo.findById(d).block().getSortOrder()).isEqualTo(10); // the other placement is untouched
    assertThat(sectionRepo.findById(c).block().getVersion()).isZero();
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC.plusMinutes(3));
    assertThat(auditFor(AuditActions.TAB).getLast().getDetail()).isEqualTo("TOP section order");

    JsonNode page = get("/api/v1/admin/pages/" + pageId);
    assertThat(ids(page.get("tabs").get(0).get("sections"))).containsExactly(c, a, b, d);
  }

  @Test
  void aListThatIsNotTheCurrentSetIsAConflict() {
    long a = createSectionId(tabId, "A");
    long b = createSectionId(tabId, "B");
    Map<String, Object> bottom = new HashMap<>();
    bottom.put("placement", "BOTTOM");
    bottom.put("body", doc("Bottom"));
    long d = json(send("POST", sections(), editor, bottom), 201).get("section").get("id").asLong();
    for (List<Long> list : List.<List<Long>>of(List.of(a), List.of(a, b, d), List.of(a, a), List.of(a, 999_999L), List.of(), List.of(b, a, a))) {
      json(send("PUT", sections() + "/order", editor, Map.of("placement", "TOP", "ids", list)), 409);
    }
    assertThat(ids(json(send("PUT", sections() + "/order", editor, Map.of("placement", "TOP", "ids", List.of(b, a))), 200))).containsExactly(b, a);
    json(send("PUT", sections() + "/order", editor, Map.of("placement", "BOTTOM", "ids", List.of(a))), 409);
  }

  @Test
  void reorderNeedsAPlacementAndAList() {
    json(send("PUT", sections() + "/order", editor, Map.of("ids", List.of())), 400);
    json(send("PUT", sections() + "/order", editor, Map.of("placement", "TOP")), 400);
    send("PUT", "/api/v1/admin/tabs/999999/sections/order", editor, Map.of("placement", "TOP", "ids", List.of())).expectStatus().isNotFound();
  }

  @Test
  void anEmptyPlacementCanBeReorderedWithAnEmptyList() {
    json(send("PUT", sections() + "/order", editor, Map.of("placement", "BOTTOM", "ids", List.of())), 200);
  }

  // ---- delete ----

  @Test
  void anAdminDeletesASectionAndItsImageRows() {
    Media one = saveMedia("6".repeat(32) + ".png", "One");
    long id = createSection(tabId, "P", docWithImage(one.getId())).get("section").get("id").asLong();
    clock.advance(Duration.ofMinutes(4));
    send("DELETE", "/api/v1/admin/sections/" + id, admin, null).expectStatus().isNoContent();
    assertThat(sectionRepo.findById(id).block()).isNull();
    assertThat(usageRepo.isUsed(one.getId()).block()).isFalse();
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC.plusMinutes(4));
    AuditLog audit = auditFor(AuditActions.SECTION).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.DELETE);
    assertThat(audit.getUserId()).isEqualTo(adminId);
    send("DELETE", "/api/v1/admin/sections/" + id, admin, null).expectStatus().isNotFound();
  }

  @Test
  void anEditorMayNotDeleteASection() {
    long id = createSectionId(tabId, "Keep");
    send("DELETE", "/api/v1/admin/sections/" + id, editor, null).expectStatus().isForbidden();
    assertThat(sectionRepo.findById(id).block()).isNotNull();
  }

  // ---- access ----

  @Test
  void sectionEndpointsNeedASignedInUser() {
    send("POST", sections(), null, Map.of("body", doc("x"))).expectStatus().isUnauthorized();
    send("PUT", sections() + "/order", null, Map.of("placement", "TOP", "ids", List.of())).expectStatus().isUnauthorized();
    send("PUT", "/api/v1/admin/sections/1", null, updateBody(0, "A", doc("x"), true)).expectStatus().isUnauthorized();
    send("DELETE", "/api/v1/admin/sections/1", null, null).expectStatus().isUnauthorized();
  }

  @Test
  void aUserWhoMustChangeThePasswordIsRefused() {
    var user = newUser("fresh@example.org", PASSWORD, com.ssasr.cms.auth.Role.EDITOR, true);
    Map<String, Object> request = new HashMap<>();
    request.put("body", doc("x"));
    send("POST", sections(), accessTokenOf(user), request).expectStatus().isForbidden();
    assertThat(sectionRepo.count().block()).isZero();
  }
}
