package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditLog;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Requirement 6.1, 6.2, 6.6, 6.7: tabs of a page. */
class TabApiTest extends ContentApiTest {
  private long pageId;

  @BeforeEach
  void aPage() {
    pageId = createPage("/tabs");
  }

  private String tabs() {
    return "/api/v1/admin/pages/" + pageId + "/tabs";
  }

  private JsonNode addTab(String title) {
    return json(send("POST", tabs(), editor, Map.of("title", title)), 201);
  }

  private static Map<String, Object> updateBody(long version, String title, String slug, boolean visible) {
    Map<String, Object> body = new HashMap<>();
    body.put("version", version);
    body.put("title", title);
    body.put("slug", slug);
    body.put("visible", visible);
    body.put("hasCodeContent", false);
    return body;
  }

  private List<Long> tabIdsInOrder() {
    JsonNode detail = get("/api/v1/admin/pages/" + pageId);
    return StreamSupport.stream(detail.get("tabs").spliterator(), false).map(t -> t.get("id").asLong()).toList();
  }

  // ---- create ----

  @Test
  void createsATabAfterTheExistingOnes() {
    clock.advance(Duration.ofMinutes(1));
    JsonNode tab = addTab("Our History!");
    assertThat(tab.get("slug").asString()).isEqualTo("our-history"); // made from the title
    assertThat(tab.get("title").asString()).isEqualTo("Our History!");
    assertThat(tab.get("sortOrder").asInt()).isEqualTo(20);
    assertThat(tab.get("visible").asBoolean()).isTrue();
    assertThat(tab.get("hasCodeContent").asBoolean()).isFalse();
    assertThat(tab.get("version").asLong()).isZero();
    assertThat(tab.get("pageId").asLong()).isEqualTo(pageId);
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC.plusMinutes(1));
    AuditLog audit = auditFor(AuditActions.TAB).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.CREATE);
    assertThat(audit.getDetail()).isEqualTo("page %d slug our-history".formatted(pageId));
  }

  @Test
  void usesAGivenSlugAndFlags() {
    JsonNode tab = json(send("POST", tabs(), editor,
        Map.of("title", "Code", "slug", "code-demo", "visible", false, "hasCodeContent", true)), 201);
    assertThat(tab.get("slug").asString()).isEqualTo("code-demo");
    assertThat(tab.get("visible").asBoolean()).isFalse();
    assertThat(tab.get("hasCodeContent").asBoolean()).isTrue();
  }

  @Test
  void numbersASlugThatIsTaken() {
    assertThat(addTab("Main").get("slug").asString()).isEqualTo("main-2"); // "main" is the first tab
    assertThat(addTab("Main").get("slug").asString()).isEqualTo("main-3");
    assertThat(addTab("???").get("slug").asString()).isEqualTo("tab");
    assertThat(addTab("???").get("slug").asString()).isEqualTo("tab-2");
  }

  @Test
  void aGivenSlugThatIsTakenIsAConflict() {
    json(send("POST", tabs(), editor, Map.of("title", "Again", "slug", "main")), 409);
    assertThat(tabRepo.countByPageId(pageId).block()).isEqualTo(1);
  }

  @Test
  void aSlugMayRepeatOnAnotherPage() {
    long other = createPage("/other");
    json(send("POST", "/api/v1/admin/pages/" + other + "/tabs", editor, Map.of("title", "x", "slug", "history")), 201);
    json(send("POST", tabs(), editor, Map.of("title", "x", "slug", "history")), 201);
  }

  @Test
  void rejectsBadTabRequests() {
    for (Map<String, Object> body : List.<Map<String, Object>>of(
        Map.of("slug", "ok"),
        Map.of("title", " "),
        Map.of("title", "t".repeat(101)),
        Map.of("title", "T", "slug", "Upper"),
        Map.of("title", "T", "slug", "has space"),
        Map.of("title", "T", "slug", "under_score"),
                Map.of("title", "T", "slug", "a".repeat(61)))) {
      json(send("POST", tabs(), editor, body), 400);
    }
    assertThat(tabRepo.countByPageId(pageId).block()).isEqualTo(1);
  }

  @Test
  void aPageHasAtMostTenTabs() {
    for (int i = 2; i <= 10; i++) {
      addTab("Tab " + i);
    }
    assertThat(tabRepo.countByPageId(pageId).block()).isEqualTo(10);
    json(send("POST", tabs(), editor, Map.of("title", "One too many")), 409);
    assertThat(tabRepo.countByPageId(pageId).block()).isEqualTo(10);
  }

  @Test
  void onlyAContentPageHasTabs() {
    long group = createGroup("/group", null);
    json(send("POST", "/api/v1/admin/pages/" + group + "/tabs", editor, Map.of("title", "x")), 409);
    send("POST", "/api/v1/admin/pages/999999/tabs", editor, Map.of("title", "x")).expectStatus().isNotFound();
  }

  // ---- update ----

  @Test
  void updatesATabAndTouchesThePage() {
    JsonNode tab = addTab("Second");
    long id = tab.get("id").asLong();
    clock.advance(Duration.ofMinutes(2));
    JsonNode saved = json(send("PUT", "/api/v1/admin/tabs/" + id, editor, updateBody(0, "Renamed", "renamed", false)), 200);
    assertThat(saved.get("title").asString()).isEqualTo("Renamed");
    assertThat(saved.get("slug").asString()).isEqualTo("renamed");
    assertThat(saved.get("visible").asBoolean()).isFalse();
    assertThat(saved.get("version").asLong()).isEqualTo(1);
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC.plusMinutes(2));
    AuditLog audit = auditFor(AuditActions.TAB).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.UPDATE);
    assertThat(audit.getDetail()).isEqualTo("changed title, slug, visible");
  }

  @Test
  void aSaveWithNoChangeDoesNotTouchThePage() {
    JsonNode tab = addTab("Second");
    clock.advance(Duration.ofMinutes(2));
    JsonNode same = json(send("PUT", "/api/v1/admin/tabs/" + tab.get("id").asLong(), editor, updateBody(0, "Second", "second", true)), 200);
    assertThat(same.get("version").asLong()).isZero();
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC);
  }

  @Test
  void aStaleVersionIsAConflict() {
    long id = addTab("Second").get("id").asLong();
    json(send("PUT", "/api/v1/admin/tabs/" + id, editor, updateBody(0, "First change", "second", true)), 200);
    send("PUT", "/api/v1/admin/tabs/" + id, editor, updateBody(0, "Second change", "second", true)).expectStatus().isEqualTo(409);
    assertThat(tabRepo.findById(id).block().getTitle()).isEqualTo("First change");
  }

  @Test
  void aSlugOfAnotherTabIsAConflict() {
    long id = addTab("Second").get("id").asLong();
    json(send("PUT", "/api/v1/admin/tabs/" + id, editor, updateBody(0, "Second", "main", true)), 409);
    assertThat(tabRepo.findById(id).block().getSlug()).isEqualTo("second");
  }

  @Test
  void rejectsBadTabUpdates() {
    long id = addTab("Second").get("id").asLong();
    Map<String, Object> noVersion = updateBody(0, "T", "t", true);
    noVersion.remove("version");
    json(send("PUT", "/api/v1/admin/tabs/" + id, editor, noVersion), 400);
    json(send("PUT", "/api/v1/admin/tabs/" + id, editor, updateBody(0, " ", "t", true)), 400);
    json(send("PUT", "/api/v1/admin/tabs/" + id, editor, updateBody(0, "T", "Bad Slug", true)), 400);
    send("PUT", "/api/v1/admin/tabs/999999", editor, updateBody(0, "T", "t", true)).expectStatus().isNotFound();
  }

  // ---- order ----

  @Test
  void reordersTabsAndRenumbersThem() {
    long first = firstTabId(pageId);
    long second = addTab("Second").get("id").asLong();
    long third = addTab("Third").get("id").asLong();
    clock.advance(Duration.ofMinutes(3));

    JsonNode result = json(send("PUT", tabs() + "/order", editor, Map.of("ids", List.of(third, first, second))), 200);
    assertThat(StreamSupport.stream(result.spliterator(), false).map(t -> t.get("id").asLong()).toList()).containsExactly(third, first, second);
    assertThat(StreamSupport.stream(result.spliterator(), false).map(t -> t.get("sortOrder").asInt()).toList()).containsExactly(10, 20, 30);
    assertThat(tabIdsInOrder()).containsExactly(third, first, second);
    assertThat(tabRepo.findById(third).block().getVersion()).isZero(); // reordering does not change versions
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC.plusMinutes(3));
    AuditLog audit = auditFor(AuditActions.PAGE).getLast();
    assertThat(audit.getDetail()).isEqualTo("tab order");
  }

  @Test
  void aListThatIsNotTheCurrentSetIsAConflict() {
    long first = firstTabId(pageId);
    long second = addTab("Second").get("id").asLong();
    long foreign = tabRepo.save(tabOf(createPage("/other"))).block().getId();
    for (List<Long> ids : List.<List<Long>>of(List.of(first), List.of(first, second, 999_999L), List.of(first, first), List.of(first, foreign),
        List.of(), List.of(first, second, second))) {
      json(send("PUT", tabs() + "/order", editor, Map.of("ids", ids)), 409);
    }
    assertThat(tabIdsInOrder()).containsExactly(first, second);
  }

  private static PageTab tabOf(long pageId) {
    return com.ssasr.cms.testsupport.Fixtures.tab(pageId, "x");
  }

  @Test
  void reorderNeedsAListAndAKnownPage() {
    json(send("PUT", tabs() + "/order", editor, Map.of()), 400);
    send("PUT", "/api/v1/admin/pages/999999/tabs/order", editor, Map.of("ids", List.of(1))).expectStatus().isNotFound();
  }

  // ---- delete ----

  @Test
  void deletesATabWithItsSectionsAndTouchesThePage() {
    long second = addTab("Second").get("id").asLong();
    createSectionId(second, "Inside");
    clock.advance(Duration.ofMinutes(4));
    send("DELETE", "/api/v1/admin/tabs/" + second, admin, null).expectStatus().isNoContent();
    assertThat(tabRepo.findById(second).block()).isNull();
    assertThat(sectionRepo.count().block()).isZero();
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC.plusMinutes(4));
    AuditLog audit = auditFor(AuditActions.TAB).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.DELETE);
    assertThat(audit.getUserId()).isEqualTo(adminId);
    send("DELETE", "/api/v1/admin/tabs/" + second, admin, null).expectStatus().isNotFound();
  }

  @Test
  void theLastTabCannotBeDeleted() {
    long only = firstTabId(pageId);
    json(send("DELETE", "/api/v1/admin/tabs/" + only, admin, null), 409);
    assertThat(tabRepo.countByPageId(pageId).block()).isEqualTo(1);
  }

  @Test
  void anEditorMayNotDeleteATab() {
    long second = addTab("Second").get("id").asLong();
    send("DELETE", "/api/v1/admin/tabs/" + second, editor, null).expectStatus().isForbidden();
    assertThat(tabRepo.findById(second).block()).isNotNull();
  }

  // ---- access ----

  @Test
  void tabEndpointsNeedASignedInUser() {
    send("POST", tabs(), null, Map.of("title", "x")).expectStatus().isUnauthorized();
    send("PUT", tabs() + "/order", null, Map.of("ids", List.of())).expectStatus().isUnauthorized();
    send("PUT", "/api/v1/admin/tabs/1", null, updateBody(0, "T", "t", true)).expectStatus().isUnauthorized();
    send("DELETE", "/api/v1/admin/tabs/1", null, null).expectStatus().isUnauthorized();
  }
}
