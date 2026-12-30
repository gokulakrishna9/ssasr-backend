package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.audit.AuditActions;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Layout spec, Requirement 17.2, 17.8 and 17.10 through the API: the depth rule, tab titles, the tab switch. */
class NavigationApiTest extends ContentApiTest {

  @Autowired PageRepository pageRepo;
  @Autowired PageTabRepository tabRepo;

  private JsonNode create(String path, Long parentId, String kind, int status) {
    Map<String, Object> body = pageBody(path, "Title of " + path);
    if (parentId != null) {
      body.put("parentId", parentId);
    }
    if (kind != null) {
      body.put("kind", kind);
    }
    return json(send("POST", "/api/v1/admin/pages", editor, body), status);
  }

  private JsonNode move(long id, Long parentId, int status) {
    JsonNode page = get("/api/v1/admin/pages/" + id).get("page");
    Map<String, Object> request = new HashMap<>();
    request.put("version", page.get("version").asLong());
    request.put("site", page.get("site").asString());
    request.put("path", page.get("path").asString());
    request.put("title", page.get("title").asString());
    request.put("menuLabel", page.get("menuLabel").asString());
    request.put("showInMenu", true);
    request.put("sortOrder", page.get("sortOrder").asInt());
    request.put("parentId", parentId);
    return json(send("PUT", "/api/v1/admin/pages/" + id, editor, request), status);
  }

  private static String parentError(JsonNode problem) {
    return problem.get("errors").toString();
  }

  @Test
  void aPageMayOnlyGoBelowATopLevelPage() {
    long top = create("/top", null, null, 201).get("page").get("id").asLong();
    long child = create("/top/child", top, null, 201).get("page").get("id").asLong();
    JsonNode refused = create("/top/child/grandchild", child, null, 400);
    assertThat(parentError(refused)).contains("parentId").contains("Sub-menus are tabs: add a tab to Title of /top/child instead.");
  }

  @Test
  void aMenuGroupStaysAtTheTopLevel() {
    long top = create("/top", null, null, 201).get("page").get("id").asLong();
    create("/group", null, "GROUP", 201);
    assertThat(parentError(create("/top/group", top, "GROUP", 400))).contains("a menu group is a header item");
  }

  @Test
  void aMoveCannotMakeAThirdLevel() {
    long a = create("/a", null, null, 201).get("page").get("id").asLong();
    long b = create("/b", null, null, 201).get("page").get("id").asLong();
    create("/b/child", b, null, 201);
    long aChild = create("/a/child", a, null, 201).get("page").get("id").asLong();
    // b has a child: below a it would make a third level
    assertThat(parentError(move(b, a, 400))).contains("a page with sub-pages cannot be placed below another page");
    // below a page that has a parent
    long lone = create("/lone", null, null, 201).get("page").get("id").asLong();
    assertThat(parentError(move(lone, aChild, 400))).contains("add a tab to Title of /a/child instead");
    // to the top level is always allowed
    move(aChild, null, 200);
  }

  @Test
  void aPageOfAnOlderDeeperTreeCanStillBeEditedWhenItsParentStays() {
    long a = create("/a", null, null, 201).get("page").get("id").asLong();
    long b = create("/a/b", a, null, 201).get("page").get("id").asLong();
    // A third level as a database from before the rule may hold it (the seed writes without the API).
    Page deep = new Page();
    deep.setSite(Site.MAIN);
    deep.setPath("/a/b/c");
    deep.setKind(PageKind.CONTENT);
    deep.setParentId(b);
    deep.setTitle("Deep");
    deep.setMenuLabel("Deep");
    deep.setShowInMenu(true);
    deep.setState(PageState.DRAFT);
    deep.setCreatedAt(LocalDateTime.of(2030, 1, 1, 0, 0));
    deep.setUpdatedAt(LocalDateTime.of(2030, 1, 1, 0, 0));
    long deepId = pageRepo.save(deep).block().getId();
    move(deepId, b, 200); // same parent: the title or other fields may change
  }

  @Test
  void aTabKeepsAPageTitleThatEditorsCanChangeOrClear() {
    long page = createPage("/titled");
    long tab = firstTabId(page);
    JsonNode view = tabView(page, tab);
    JsonNode saved = updateTab(tab, view, "History of SSASR", 200);
    assertThat(saved.get("pageTitle").asString()).isEqualTo("History of SSASR");
    JsonNode kept = updateTab(tab, saved, null, 200);
    assertThat(kept.get("pageTitle").asString()).isEqualTo("History of SSASR");
    JsonNode cleared = updateTab(tab, kept, "  ", 200);
    assertThat(cleared.get("pageTitle").isNull()).isTrue();
  }

  private JsonNode tabView(long pageId, long tabId) {
    for (JsonNode t : get("/api/v1/admin/pages/" + pageId).get("tabs")) {
      if (t.get("id").asLong() == tabId) {
        return t;
      }
    }
    throw new AssertionError("no tab " + tabId);
  }

  private JsonNode updateTab(long tabId, JsonNode current, String pageTitle, int status) {
    Map<String, Object> request = new HashMap<>();
    request.put("version", current.get("version").asLong());
    request.put("title", current.get("title").asString());
    request.put("slug", current.get("slug").asString());
    request.put("visible", current.get("visible").asBoolean());
    request.put("hasCodeContent", current.get("hasCodeContent").asBoolean());
    if (pageTitle != null) {
      request.put("pageTitle", pageTitle);
    }
    return json(send("PUT", "/api/v1/admin/tabs/" + tabId, editor, request), status);
  }

  @Test
  void onlyAnAdminSwitchesATabsBuiltInLayoutAndNotForTheInterleavedTabs() {
    long page = createPage("/biophoton/researchers");
    long tabId = firstTabId(page);
    PageTab tab = tabRepo.findById(tabId).block();
    tab.setBuiltInLayout(true);
    tab.setLegacyPath("/biophoton/about/history");
    tabRepo.save(tab).block();
    long version = tabRepo.findById(tabId).block().getVersion();

    send("PUT", "/api/v1/admin/tabs/" + tabId + "/built-in-layout", editor, Map.of("version", version, "enabled", false))
        .expectStatus().isForbidden();
    JsonNode off = json(send("PUT", "/api/v1/admin/tabs/" + tabId + "/built-in-layout", admin, Map.of("version", version, "enabled", false)), 200);
    assertThat(off.get("builtInLayout").asBoolean()).isFalse();
    assertThat(auditFor(AuditActions.TAB).getLast().getDetail()).isEqualTo("built-in layout off");

    PageTab interleaved = tabRepo.findById(tabId).block();
    interleaved.setBuiltInLayout(true);
    interleaved.setLegacyPath("/biophoton/researchers/directory");
    tabRepo.save(interleaved).block();
    long v2 = tabRepo.findById(tabId).block().getVersion();
    JsonNode refused = json(send("PUT", "/api/v1/admin/tabs/" + tabId + "/built-in-layout", admin, Map.of("version", v2, "enabled", false)), 409);
    assertThat(refused.get("detail").asString()).contains("keeps its built-in layout");
  }
}
