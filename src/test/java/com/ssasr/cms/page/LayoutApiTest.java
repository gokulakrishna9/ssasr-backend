package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.audit.AuditActions;
import db.migration.V6__built_in_layout;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;

/** Layout spec, Requirements 8 and 14: section layout, tab bar style and the built-in layout setting through the API. */
class LayoutApiTest extends ContentApiTest {

  @Autowired PageRepository pageRepo;

  private long pageId;
  private long tabId;

  @BeforeEach
  void aPageWithATab() {
    pageId = createPage("/layout");
    tabId = firstTabId(pageId);
  }

  private static Map<String, Object> layout(Object xs, Object sm, Object md, Object lg, Object newRow, Object cardStyle) {
    Map<String, Object> l = new HashMap<>();
    l.put("xs", xs);
    l.put("sm", sm);
    l.put("md", md);
    l.put("lg", lg);
    l.put("newRow", newRow);
    l.put("cardStyle", cardStyle);
    return l;
  }

  private static Map<String, Object> sectionBody(String heading, Object layout) {
    Map<String, Object> request = new HashMap<>();
    request.put("heading", heading);
    request.put("body", doc("Text of " + heading));
    if (layout != null) {
      request.put("layout", layout);
    }
    return request;
  }

  private JsonNode createWith(Object layout) {
    return json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, sectionBody("Part", layout)), 201).get("section");
  }

  private JsonNode updateWith(JsonNode section, Object layout, int status) {
    Map<String, Object> request = new HashMap<>();
    request.put("version", section.get("version").asLong());
    request.put("heading", section.get("heading").asString());
    request.put("body", section.get("body"));
    request.put("visible", true);
    if (layout != null) {
      request.put("layout", layout);
    }
    return json(send("PUT", "/api/v1/admin/sections/" + section.get("id").asLong(), editor, request), status);
  }

  private static void assertLayout(JsonNode layout, int xs, int sm, int md, int lg, boolean newRow, String cardStyle) {
    assertThat(layout.get("xs").asInt()).isEqualTo(xs);
    assertThat(layout.get("sm").asInt()).isEqualTo(sm);
    assertThat(layout.get("md").asInt()).isEqualTo(md);
    assertThat(layout.get("lg").asInt()).isEqualTo(lg);
    assertThat(layout.get("newRow").asBoolean()).isEqualTo(newRow);
    assertThat(layout.get("cardStyle").asString()).isEqualTo(cardStyle);
  }

  private JsonNode pageView() {
    return get("/api/v1/admin/pages/" + pageId).get("page");
  }

  private JsonNode publish() {
    return json(send("POST", "/api/v1/admin/pages/" + pageId + "/publish", editor, null), 200);
  }

  private JsonNode publicPage() {
    return json(send("GET", "/api/v1/pages?path=/layout", null, null), 200);
  }

  // ---- defaults (8.2, 8.3) ----

  @Test
  void aSectionWithoutLayoutGetsTodaysLook() {
    assertLayout(createWith(null).get("layout"), 12, 12, 12, 12, true, "PLAIN");
    assertThat(pageView().get("tabStyle").asString()).isEqualTo("STANDARD");
    assertThat(pageView().get("builtInLayout").asBoolean()).isFalse();
  }

  // ---- values (8.1, 8.4, 8.5) ----

  @Test
  void aLayoutIsStoredOnCreateAndReplacedOnUpdate() {
    JsonNode created = createWith(layout(12, 6, 4, 3, false, "RAISED"));
    assertLayout(created.get("layout"), 12, 6, 4, 3, false, "RAISED");

    clock.advance(Duration.ofMinutes(5));
    JsonNode updated = updateWith(created, layout(6, 6, 6, 6, true, "OUTLINED"), 200).get("section");
    assertLayout(updated.get("layout"), 6, 6, 6, 6, true, "OUTLINED");
    assertThat(updated.get("version").asLong()).isEqualTo(created.get("version").asLong() + 1);
    assertThat(pageUpdatedAt(pageId)).isEqualTo(NOW_UTC.plusMinutes(5));
    AuditLog audit = auditFor(AuditActions.SECTION).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.UPDATE);
    assertThat(audit.getDetail()).isEqualTo("changed layout");
  }

  @Test
  void anUpdateWithoutLayoutKeepsTheStoredOne() {
    JsonNode created = createWith(layout(12, 12, 6, 6, true, "TINTED"));
    JsonNode updated = updateWith(created, null, 200).get("section");
    assertLayout(updated.get("layout"), 12, 12, 6, 6, true, "TINTED");
    assertThat(updated.get("version").asLong()).isEqualTo(created.get("version").asLong()); // nothing changed
  }

  @Test
  void widthsOutsideOneToTwelveAndUnknownStylesAreRefused() {
    for (Object bad : new Object[] {
        layout(0, 12, 12, 12, true, "PLAIN"), layout(12, 13, 12, 12, true, "PLAIN"), layout(12, 12, -1, 12, true, "PLAIN"),
        layout(12, 12, 12, null, true, "PLAIN"), layout(12, 12, 12, 12, null, "PLAIN"), layout(12, 12, 12, 12, true, null)}) {
      JsonNode problem = json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, sectionBody("Bad", bad)), 400);
      assertThat(problem.get("errors").toString()).as(bad.toString()).contains("layout.");
    }
    for (Object bad : new Object[] {layout(12, 12, 12, 12, true, "SHADOW"), layout("wide", 12, 12, 12, true, "PLAIN"), "full-width"}) {
      send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, sectionBody("Bad", bad)).expectStatus().isBadRequest();
    }
  }

  @Test
  void aStaleVersionIsRefused() {
    JsonNode created = createWith(null);
    updateWith(created, layout(6, 6, 6, 6, true, "PLAIN"), 200);
    updateWith(created, layout(4, 4, 4, 4, true, "PLAIN"), 409);
  }

  // ---- public output (8.6) ----

  @Test
  void visitorsGetTheLayoutOnlyWhenItIsNotTheDefault() {
    createWith(null);
    createWith(layout(12, 12, 6, 6, false, "RAISED"));
    publish();
    JsonNode sections = publicPage().get("tabs").get(0).get("sections");
    assertThat(sections.get(0).has("layout")).isFalse();
    assertLayout(sections.get(1).get("layout"), 12, 12, 6, 6, false, "RAISED");
    assertThat(publicPage().get("tabStyle").asString()).isEqualTo("STANDARD");
    assertThat(publicPage().get("builtInLayout").asBoolean()).isFalse();
  }

  // ---- tab bar style (8.3, 8.4) ----

  @Test
  void theTabStyleIsSavedWithThePageFields() {
    JsonNode page = pageView();
    Map<String, Object> request = updateRequest(page);
    request.put("tabStyle", "PILLS");
    JsonNode saved = json(send("PUT", "/api/v1/admin/pages/" + pageId, editor, request), 200).get("page");
    assertThat(saved.get("tabStyle").asString()).isEqualTo("PILLS");
    assertThat(auditFor(AuditActions.PAGE).getLast().getDetail()).isEqualTo("changed tabStyle");

    Map<String, Object> without = updateRequest(saved);
    assertThat(json(send("PUT", "/api/v1/admin/pages/" + pageId, editor, without), 200).get("page").get("tabStyle").asString())
        .isEqualTo("PILLS");

    Map<String, Object> bad = updateRequest(saved);
    bad.put("tabStyle", "FLOATING");
    send("PUT", "/api/v1/admin/pages/" + pageId, editor, bad).expectStatus().isBadRequest();
  }

  private static Map<String, Object> updateRequest(JsonNode page) {
    Map<String, Object> request = new HashMap<>();
    request.put("version", page.get("version").asLong());
    request.put("site", page.get("site").asString());
    request.put("path", page.get("path").asString());
    request.put("title", page.get("title").asString());
    request.put("menuLabel", page.get("menuLabel").asString());
    request.put("showInMenu", page.get("showInMenu").asBoolean());
    request.put("sortOrder", page.get("sortOrder").asInt());
    return request;
  }

  // ---- built-in layout (14.1, 14.4, 14.5) ----

  private WebTestClient.ResponseSpec builtIn(long id, String token, boolean enabled) {
    long version = get("/api/v1/admin/pages/" + id).get("page").get("version").asLong();
    return send("PUT", "/api/v1/admin/pages/" + id + "/built-in-layout", token, Map.of("version", version, "enabled", enabled));
  }

  @Test
  void onlyAnAdminSwitchesTheBuiltInLayoutAndItIsAudited() {
    builtIn(pageId, editor, true).expectStatus().isForbidden();
    JsonNode on = json(builtIn(pageId, admin, true), 200).get("page");
    assertThat(on.get("builtInLayout").asBoolean()).isTrue();
    assertThat(auditFor(AuditActions.PAGE).getLast().getDetail()).isEqualTo("built-in layout on");
    publish();
    assertThat(publicPage().get("builtInLayout").asBoolean()).isTrue();

    JsonNode off = json(builtIn(pageId, admin, false), 200).get("page");
    assertThat(off.get("builtInLayout").asBoolean()).isFalse();
    assertThat(auditFor(AuditActions.PAGE).getLast().getDetail()).isEqualTo("built-in layout off");
  }

  @Test
  void theInterleavedPagesKeepTheirBuiltInLayout() {
    long home = createPage("/biophoton");
    json(builtIn(home, admin, true), 200);
    JsonNode problem = json(builtIn(home, admin, false), 409);
    assertThat(problem.get("detail").asString()).contains("keeps its built-in layout");
    assertThat(get("/api/v1/admin/pages/" + home).get("page").get("builtInLayout").asBoolean()).isTrue();
  }

  @Test
  void aStaleVersionDoesNotSwitchTheBuiltInLayout() {
    long version = pageView().get("version").asLong();
    json(builtIn(pageId, admin, true), 200);
    send("PUT", "/api/v1/admin/pages/" + pageId + "/built-in-layout", admin, Map.of("version", version, "enabled", false))
        .expectStatus().isEqualTo(409);
  }

  // ---- the migration V6 (14.1) ----

  @Test
  void theMigrationMarksOnlyTheListedContentPages() throws Exception {
    long members = createPage("/members");
    long research = createPage("/biophoton/researchers/directory");
    long other = createPage("/other");
    try (Connection connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
      Context context = mock(Context.class);
      when(context.getConnection()).thenReturn(connection);
      new V6__built_in_layout().migrate(context);
    }
    assertThat(pageRepo.findById(members).block().isBuiltInLayout()).isTrue();
    assertThat(pageRepo.findById(research).block().isBuiltInLayout()).isTrue();
    assertThat(pageRepo.findById(other).block().isBuiltInLayout()).isFalse();
    assertThat(pageRepo.findById(pageId).block().isBuiltInLayout()).isFalse();
  }
}
