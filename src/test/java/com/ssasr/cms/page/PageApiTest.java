package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.media.Media;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.JsonNode;

/** Requirement 6.1 to 6.5, 6.8, 6.9 and 8.3: the page endpoints of the admin API. */
class PageApiTest extends ContentApiTest {
  private static final String PAGES = "/api/v1/admin/pages";

  private static List<String> values(JsonNode array, String field) {
    return StreamSupport.stream(array.spliterator(), false).map(n -> n.get(field).asString()).toList();
  }

  private static List<String> errorFields(JsonNode problem) {
    return values(problem.get("errors"), "field");
  }

  // ---- create ----

  @Test
  void createsAContentPageWithItsFirstTab() {
    var response = send("POST", PAGES, editor, pageBody("/about/history", "History"))
        .expectStatus().isCreated().expectBody(JsonNode.class).returnResult();
    JsonNode page = response.getResponseBody().get("page");
    assertThat(response.getResponseHeaders().getFirst(HttpHeaders.LOCATION)).isEqualTo(PAGES + "/" + page.get("id").asLong());
    assertThat(page.get("state").asString()).isEqualTo("DRAFT");
    assertThat(page.get("kind").asString()).isEqualTo("CONTENT");
    assertThat(page.get("version").asLong()).isZero();
    assertThat(page.get("menuLabel").asString()).isEqualTo("History"); // defaults to the title
    assertThat(page.get("showInMenu").asBoolean()).isTrue();
    assertThat(page.get("updatedBy").asLong()).isEqualTo(editorId);
    assertThat(response.getResponseBody().get("warnings")).isEmpty();

    JsonNode detail = get(PAGES + "/" + page.get("id").asLong());
    assertThat(detail.get("tabs")).hasSize(1);
    assertThat(detail.get("tabs").get(0).get("slug").asString()).isEqualTo("main");
    assertThat(detail.get("tabs").get(0).get("title").asString()).isEqualTo("Main");
    assertThat(detail.get("tabs").get(0).get("visible").asBoolean()).isTrue();

    AuditLog audit = auditFor(AuditActions.PAGE).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.CREATE);
    assertThat(audit.getUserId()).isEqualTo(editorId);
    assertThat(audit.getDetail()).isEqualTo("CONTENT /about/history");
  }

  @Test
  void createsTheHomePage() {
    json(send("POST", PAGES, editor, pageBody("/", "Home")), 201);
  }

  @Test
  void createsAGroupWithoutTabs() {
    long id = createGroup("/biophoton/about", null);
    JsonNode detail = get(PAGES + "/" + id);
    assertThat(detail.get("page").get("kind").asString()).isEqualTo("GROUP");
    assertThat(detail.get("tabs")).isEmpty();
  }

  @Test
  void aLinkGetsAPlaceholderPathAndNoTabs() {
    Map<String, Object> body = new HashMap<>();
    body.put("site", "MAIN");
    body.put("kind", "LINK");
    body.put("title", "Shop");
    body.put("linkTarget", "https://shop.example.org/");
    body.put("path", "/ignored");
    JsonNode page = json(send("POST", PAGES, editor, body), 201).get("page");
    long id = page.get("id").asLong();
    assertThat(page.get("path").asString()).isEqualTo("/_link/" + id);
    assertThat(page.get("linkTarget").asString()).isEqualTo("https://shop.example.org/");
    assertThat(get(PAGES + "/" + id).get("tabs")).isEmpty();
    assertThat(pageRepo.findById(id).block().getPath()).isEqualTo("/_link/" + id);
  }

  @Test
  void twoLinksDoNotCollide() {
    for (int i = 0; i < 2; i++) {
      Map<String, Object> body = new HashMap<>();
      body.put("site", "MAIN");
      body.put("kind", "LINK");
      body.put("title", "Link " + i);
      body.put("linkTarget", "/target-" + i);
      json(send("POST", PAGES, editor, body), 201);
    }
    assertThat(pageRepo.count().block()).isEqualTo(2);
  }

  @Test
  void createsBelowAParent() {
    long group = createGroup("/biophoton", null);
    Map<String, Object> body = pageBody("/biophoton/history", "History");
    body.put("parentId", group);
    body.put("sortOrder", 30);
    body.put("showInMenu", false);
    body.put("menuLabel", "Past");
    body.put("metaDescription", "About the past");
    JsonNode page = json(send("POST", PAGES, editor, body), 201).get("page");
    assertThat(page.get("parentId").asLong()).isEqualTo(group);
    assertThat(page.get("sortOrder").asInt()).isEqualTo(30);
    assertThat(page.get("showInMenu").asBoolean()).isFalse();
    assertThat(page.get("menuLabel").asString()).isEqualTo("Past");
    assertThat(page.get("metaDescription").asString()).isEqualTo("About the past");
  }

  @Test
  void rejectsBadCreateRequestsAndNamesTheField() {
    record Case(String field, Map<String, Object> body) {}
    List<Case> cases = List.of(
        new Case("title", withoutKey(pageBody("/x", "T"), "title")),
        new Case("title", pageBody("/x", "   ")),
        new Case("title", pageBody("/x", "t".repeat(201))),
        new Case("site", withoutKey(pageBody("/x", "T"), "site")),
        new Case("path", withoutKey(pageBody("/x", "T"), "path")),
        new Case("path", pageBody("/About", "T")),
        new Case("path", pageBody("/about/", "T")),
        new Case("path", pageBody("about", "T")),
        new Case("path", pageBody("/a b", "T")),
        new Case("path", pageBody("/a//b", "T")),
        new Case("path", pageBody("/" + "a".repeat(200), "T")),
        new Case("path", pageBody("/_link/5", "T")),
        new Case("metaDescription", with(pageBody("/x", "T"), "metaDescription", "m".repeat(301))),
        new Case("menuLabel", with(pageBody("/x", "T"), "menuLabel", "m".repeat(201))),
        new Case("linkTarget", with(pageBody("/x", "T"), "linkTarget", "/elsewhere")),
        new Case("parentId", with(pageBody("/x", "T"), "parentId", 999_999)));
    for (Case c : cases) {
      JsonNode problem = json(send("POST", PAGES, editor, c.body()), 400);
      assertThat(errorFields(problem)).as(c.body().toString()).contains(c.field());
    }
    Map<String, Object> link = pageBody("/x", "T");
    link.put("kind", "LINK");
    assertThat(errorFields(json(send("POST", PAGES, editor, link), 400))).contains("linkTarget");
    link.put("linkTarget", "javascript:alert(1)");
    assertThat(errorFields(json(send("POST", PAGES, editor, link), 400))).contains("linkTarget");
    assertThat(pageRepo.count().block()).isZero();
  }

  @Test
  void aLinkCannotBeAParent() {
    Map<String, Object> link = new HashMap<>();
    link.put("site", "MAIN");
    link.put("kind", "LINK");
    link.put("title", "L");
    link.put("linkTarget", "/x");
    long linkId = json(send("POST", PAGES, editor, link), 201).get("page").get("id").asLong();
    Map<String, Object> child = pageBody("/child", "Child");
    child.put("parentId", linkId);
    assertThat(errorFields(json(send("POST", PAGES, editor, child), 400))).contains("parentId");
  }

  @Test
  void aDuplicatePathIsAConflict() {
    createPage("/same");
    JsonNode problem = json(send("POST", PAGES, editor, pageBody("/same", "Other")), 409);
    assertThat(problem.get("detail").asString()).contains("path");
    assertThat(pageRepo.count().block()).isEqualTo(1);
  }

  @Test
  void aPathIsUniqueAcrossSites() {
    createPage("/shared");
    Map<String, Object> other = pageBody("/shared", "Other");
    other.put("site", "BIOPHOTON");
    json(send("POST", PAGES, editor, other), 409);
  }

  @Test
  void aTitleWithAClaimTermIsSavedWithAWarning() {
    JsonNode saved = json(send("POST", PAGES, editor, pageBody("/claims", "A patent pending method")), 201);
    assertThat(saved.get("warnings")).hasSize(1);
    assertThat(saved.get("warnings").get(0).get("term").asString()).isEqualTo("patent");
    assertThat(saved.get("warnings").get(0).get("field").asString()).isEqualTo("title");
    assertThat(saved.get("warnings").get(0).get("sectionId").isNull()).isTrue();
  }

  // ---- access ----

  @Test
  void everyPageEndpointNeedsASignedInUser() {
    send("GET", PAGES, null, null).expectStatus().isUnauthorized();
    send("GET", PAGES + "/1", null, null).expectStatus().isUnauthorized();
    send("POST", PAGES, null, pageBody("/x", "T")).expectStatus().isUnauthorized();
    send("PUT", PAGES + "/1", null, Map.of("version", 0)).expectStatus().isUnauthorized();
    send("POST", PAGES + "/1/publish", null, null).expectStatus().isUnauthorized();
    send("DELETE", PAGES + "/1", null, null).expectStatus().isUnauthorized();
  }

  @Test
  void anEditorMayNotDeleteAPage() {
    long id = createPage("/keep");
    send("DELETE", PAGES + "/" + id, editor, null).expectStatus().isForbidden();
    assertThat(pageRepo.findById(id).block()).isNotNull();
  }

  // ---- list and read ----

  @Test
  void listsWithFiltersSortAndPaging() {
    createPage("/b-page");
    createPage("/a-page");
    long group = createGroup("/c-group", null);
    Map<String, Object> bio = pageBody("/biophoton/x", "Bio X");
    bio.put("site", "BIOPHOTON");
    json(send("POST", PAGES, editor, bio), 201);
    json(send("POST", PAGES + "/" + group + "/publish", editor, null), 200);

    JsonNode all = get(PAGES + "?sort=path&order=asc");
    assertThat(all.get("totalElements").asLong()).isEqualTo(4);
    assertThat(values(all.get("items"), "path")).containsExactly("/a-page", "/b-page", "/biophoton/x", "/c-group");

    assertThat(values(get(PAGES + "?sort=path&order=desc").get("items"), "path").getFirst()).isEqualTo("/c-group");
    assertThat(values(get(PAGES + "?site=BIOPHOTON").get("items"), "path")).containsExactly("/biophoton/x");
    assertThat(values(get(PAGES + "?state=PUBLISHED").get("items"), "path")).containsExactly("/c-group");
    assertThat(values(get(PAGES + "?kind=GROUP").get("items"), "path")).containsExactly("/c-group");
    assertThat(get(PAGES + "?q=a-page").get("totalElements").asLong()).isEqualTo(1);
    assertThat(get(PAGES + "?q=100%25").get("totalElements").asLong()).isZero(); // a percent sign is not a wildcard

    JsonNode second = get(PAGES + "?sort=path&order=asc&page=1&size=3");
    assertThat(values(second.get("items"), "path")).containsExactly("/c-group");
    assertThat(second.get("page").asInt()).isEqualTo(1);
    assertThat(second.get("size").asInt()).isEqualTo(3);
  }

  @Test
  void theDefaultListIsNewestChangeFirst() {
    createPage("/old");
    clock.advance(java.time.Duration.ofMinutes(5));
    createPage("/new");
    assertThat(values(get(PAGES).get("items"), "path")).containsExactly("/new", "/old");
  }

  @Test
  void rejectsBadListParameters() {
    send("GET", PAGES + "?size=101", editor, null).expectStatus().isBadRequest();
    send("GET", PAGES + "?page=-1", editor, null).expectStatus().isBadRequest();
    send("GET", PAGES + "?sort=password", editor, null).expectStatus().isBadRequest();
    send("GET", PAGES + "?order=sideways", editor, null).expectStatus().isBadRequest();
    send("GET", PAGES + "?state=DELETED", editor, null).expectStatus().isBadRequest();
    send("GET", PAGES + "?site=MARS", editor, null).expectStatus().isBadRequest();
  }

  @Test
  void aPageIsReadWithHiddenTabsAndSections() {
    long id = createPage("/read");
    long tab = firstTabId(id);
    long visible = createSectionId(tab, "Visible");
    long hidden = createSectionId(tab, "Hidden");
    json(send("PUT", "/api/v1/admin/sections/" + hidden, editor,
        Map.of("version", 0, "heading", "Hidden", "body", doc("Secret"), "visible", false)), 200);
    json(send("POST", PAGES + "/" + id + "/tabs", editor, Map.of("title", "Second", "visible", false)), 201);

    JsonNode detail = get(PAGES + "/" + id);
    assertThat(detail.get("tabs")).hasSize(2);
    assertThat(detail.get("tabs").get(1).get("visible").asBoolean()).isFalse();
    JsonNode sections = detail.get("tabs").get(0).get("sections");
    assertThat(sections).hasSize(2);
    assertThat(sections.get(0).get("id").asLong()).isEqualTo(visible);
    assertThat(sections.get(1).get("visible").asBoolean()).isFalse();
    assertThat(sections.get(1).get("body").get("type").asString()).isEqualTo("doc");
  }

  @Test
  void aMissingPageIsNotFound() {
    send("GET", PAGES + "/999999", editor, null).expectStatus().isNotFound();
    send("GET", PAGES + "/abc", editor, null).expectStatus().isBadRequest();
    send("PUT", PAGES + "/999999", editor, updateBody(0, "/x", "T")).expectStatus().isNotFound();
    send("POST", PAGES + "/999999/publish", editor, null).expectStatus().isNotFound();
    send("DELETE", PAGES + "/999999", admin, null).expectStatus().isNotFound();
  }

  // ---- update ----

  private static Map<String, Object> updateBody(long version, String path, String title) {
    Map<String, Object> body = new HashMap<>();
    body.put("version", version);
    body.put("site", "MAIN");
    body.put("path", path);
    body.put("title", title);
    body.put("menuLabel", title);
    body.put("showInMenu", true);
    body.put("sortOrder", 0);
    return body;
  }

  @Test
  void updatesAPageAndRaisesTheVersion() {
    long id = createPage("/old-path");
    clock.advance(java.time.Duration.ofMinutes(1));
    Map<String, Object> body = updateBody(0, "/new-path", "New title");
    body.put("sortOrder", 40);
    body.put("metaDescription", "Description");
    JsonNode saved = json(send("PUT", PAGES + "/" + id, editor, body), 200).get("page");
    assertThat(saved.get("path").asString()).isEqualTo("/new-path");
    assertThat(saved.get("title").asString()).isEqualTo("New title");
    assertThat(saved.get("sortOrder").asInt()).isEqualTo(40);
    assertThat(saved.get("version").asLong()).isEqualTo(1);
    assertThat(pageUpdatedAt(id)).isEqualTo(NOW_UTC.plusMinutes(1));
    AuditLog audit = auditFor(AuditActions.PAGE).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.UPDATE);
    assertThat(audit.getDetail()).isEqualTo("changed path, title, menuLabel, sortOrder, metaDescription");
  }

  @Test
  void aSaveWithNoChangeKeepsTheVersion() {
    long id = createPage("/same");
    Map<String, Object> body = updateBody(0, "/same", "Title of /same");
    JsonNode saved = json(send("PUT", PAGES + "/" + id, editor, body), 200).get("page");
    assertThat(saved.get("version").asLong()).isZero();
  }

  @Test
  void aStaleVersionIsAConflictAndOverwritesNothing() {
    long id = createPage("/p");
    json(send("PUT", PAGES + "/" + id, editor, updateBody(0, "/p", "First")), 200);
    send("PUT", PAGES + "/" + id, editor, updateBody(0, "/p", "Second")).expectStatus().isEqualTo(409);
    assertThat(pageRepo.findById(id).block().getTitle()).isEqualTo("First");
    json(send("PUT", PAGES + "/" + id, editor, updateBody(1, "/p", "Second")), 200);
  }

  @Test
  void anUpdateNeedsAVersionAndValidFields() {
    long id = createPage("/p");
    Map<String, Object> noVersion = updateBody(0, "/p", "T");
    noVersion.remove("version");
    assertThat(errorFields(json(send("PUT", PAGES + "/" + id, editor, noVersion), 400))).contains("version");
    assertThat(errorFields(json(send("PUT", PAGES + "/" + id, editor, updateBody(0, "/Bad Path", "T")), 400))).contains("path");
    assertThat(errorFields(json(send("PUT", PAGES + "/" + id, editor, updateBody(0, "/p", " ")), 400))).contains("title");
    Map<String, Object> noPath = updateBody(0, "/p", "T");
    noPath.remove("path");
    assertThat(errorFields(json(send("PUT", PAGES + "/" + id, editor, noPath), 400))).contains("path");
  }

  @Test
  void movingToAnExistingPathIsAConflict() {
    createPage("/taken");
    long id = createPage("/mine");
    json(send("PUT", PAGES + "/" + id, editor, updateBody(0, "/taken", "T")), 409);
    assertThat(pageRepo.findById(id).block().getPath()).isEqualTo("/mine");
  }

  @Test
  void aPageCannotBecomeItsOwnAncestor() {
    long top = createGroup("/top", null);
    long middle = createGroup("/top/middle", top);
    long bottom = createGroup("/top/middle/bottom", middle);

    Map<String, Object> self = updateBody(0, "/top", "Group /top");
    self.put("parentId", top);
    assertThat(errorFields(json(send("PUT", PAGES + "/" + top, editor, self), 400))).contains("parentId");

    Map<String, Object> loop = updateBody(0, "/top", "Group /top");
    loop.put("parentId", bottom);
    assertThat(errorFields(json(send("PUT", PAGES + "/" + top, editor, loop), 400))).contains("parentId");
    assertThat(pageRepo.findById(top).block().getParentId()).isNull();
  }

  @Test
  void aLinkKeepsItsPlaceholderPathWhenChanged() {
    Map<String, Object> create = new HashMap<>();
    create.put("site", "MAIN");
    create.put("kind", "LINK");
    create.put("title", "Shop");
    create.put("linkTarget", "/shop");
    JsonNode page = json(send("POST", PAGES, editor, create), 201).get("page");
    long id = page.get("id").asLong();
    String placeholder = page.get("path").asString();

    Map<String, Object> body = updateBody(page.get("version").asLong(), "/should-be-ignored", "Shop now");
    body.put("linkTarget", "https://shop.example.org");
    JsonNode saved = json(send("PUT", PAGES + "/" + id, editor, body), 200).get("page");
    assertThat(saved.get("path").asString()).isEqualTo(placeholder);
    assertThat(saved.get("linkTarget").asString()).isEqualTo("https://shop.example.org");

    body.put("version", saved.get("version").asLong());
    body.put("linkTarget", "javascript:alert(1)");
    assertThat(errorFields(json(send("PUT", PAGES + "/" + id, editor, body), 400))).contains("linkTarget");
  }

  // ---- state ----

  @Test
  void followsTheStateMachine() {
    long id = createPage("/life");
    assertThat(state(send("POST", PAGES + "/" + id + "/publish", editor, null), 200)).isEqualTo("PUBLISHED");
    send("POST", PAGES + "/" + id + "/publish", editor, null).expectStatus().isEqualTo(409);
    send("POST", PAGES + "/" + id + "/restore", editor, null).expectStatus().isEqualTo(409);
    assertThat(state(send("POST", PAGES + "/" + id + "/unpublish", editor, null), 200)).isEqualTo("DRAFT");
    send("POST", PAGES + "/" + id + "/unpublish", editor, null).expectStatus().isEqualTo(409);
    send("POST", PAGES + "/" + id + "/archive", editor, null).expectStatus().isEqualTo(409); // DRAFT to ARCHIVED is not allowed
    json(send("POST", PAGES + "/" + id + "/publish", editor, null), 200);
    assertThat(state(send("POST", PAGES + "/" + id + "/archive", editor, null), 200)).isEqualTo("ARCHIVED");
    send("POST", PAGES + "/" + id + "/publish", editor, null).expectStatus().isEqualTo(409);
    send("POST", PAGES + "/" + id + "/unpublish", editor, null).expectStatus().isEqualTo(409);
    assertThat(state(send("POST", PAGES + "/" + id + "/restore", editor, null), 200)).isEqualTo("DRAFT");

    List<String> actions = auditFor(AuditActions.PAGE).stream().map(AuditLog::getAction).toList();
    assertThat(actions).containsExactly(AuditActions.CREATE, AuditActions.PUBLISH, AuditActions.UNPUBLISH, AuditActions.PUBLISH,
        AuditActions.ARCHIVE, AuditActions.RESTORE);
    assertThat(auditFor(AuditActions.PAGE).get(1).getDetail()).isEqualTo("DRAFT -> PUBLISHED");
  }

  private String state(org.springframework.test.web.reactive.server.WebTestClient.ResponseSpec response, int status) {
    return json(response, status).get("page").get("state").asString();
  }

  @Test
  void aStateChangeWithAStaleVersionIsAConflict() {
    long id = createPage("/p");
    json(send("PUT", PAGES + "/" + id, editor, updateBody(0, "/p", "Changed")), 200);
    send("POST", PAGES + "/" + id + "/publish", editor, Map.of("version", 0)).expectStatus().isEqualTo(409);
    assertThat(pageRepo.findById(id).block().getState()).isEqualTo(PageState.DRAFT);
    json(send("POST", PAGES + "/" + id + "/publish", editor, Map.of("version", 1)), 200);
  }

  @Test
  void aPublishedParentCannotBeArchivedOrDeletedWhileAChildIsPublished() {
    long parent = createGroup("/parent", null);
    long child = createGroup("/parent/child", parent);
    json(send("POST", PAGES + "/" + parent + "/publish", editor, null), 200);
    json(send("POST", PAGES + "/" + child + "/publish", editor, null), 200);

    send("POST", PAGES + "/" + parent + "/archive", editor, null).expectStatus().isEqualTo(409);
    JsonNode refused = json(send("DELETE", PAGES + "/" + parent, admin, null), 409);
    assertThat(refused.get("detail").asString()).contains("published child");
    assertThat(pageRepo.findById(parent).block().getState()).isEqualTo(PageState.PUBLISHED);

    json(send("POST", PAGES + "/" + child + "/unpublish", editor, null), 200);
    json(send("POST", PAGES + "/" + parent + "/archive", editor, null), 200);
  }

  @Test
  void aPageWithAnyChildCannotBeDeleted() {
    long parent = createGroup("/parent", null);
    long child = createGroup("/parent/child", parent);
    JsonNode refused = json(send("DELETE", PAGES + "/" + parent, admin, null), 409);
    assertThat(refused.get("detail").asString()).contains("child pages");
    send("DELETE", PAGES + "/" + child, admin, null).expectStatus().isNoContent();
    send("DELETE", PAGES + "/" + parent, admin, null).expectStatus().isNoContent();
  }

  // ---- publishing rules ----

  @Test
  void publishingIsRefusedWhileAnImageHasNoAltText() {
    Media noAlt = saveMedia("a".repeat(32) + ".png", null);
    Media blankAlt = saveMedia("b".repeat(32) + ".png", "   ");
    Media fine = saveMedia("c".repeat(32) + ".png", "A square");
    long id = createPage("/pictures");
    long tab = firstTabId(id);
    createSection(tab, "One", docWithImage(noAlt.getId()));
    createSection(tab, "Two", docWithImage(blankAlt.getId()));
    createSection(tab, "Three", docWithImage(fine.getId()));

    JsonNode problem = json(send("POST", PAGES + "/" + id + "/publish", editor, null), 400);
    assertThat(errorFields(problem)).containsExactlyInAnyOrder("media." + noAlt.getId(), "media." + blankAlt.getId());
    assertThat(pageRepo.findById(id).block().getState()).isEqualTo(PageState.DRAFT);

    noAlt.setAltText("First");
    blankAlt.setAltText("Second");
    mediaRepo.save(noAlt).block();
    mediaRepo.save(blankAlt).block();
    json(send("POST", PAGES + "/" + id + "/publish", editor, null), 200);
  }

  @Test
  void anImageInAHiddenTabAlsoNeedsAltText() {
    Media noAlt = saveMedia("d".repeat(32) + ".png", null);
    long id = createPage("/hidden-picture");
    long second = json(send("POST", PAGES + "/" + id + "/tabs", editor, Map.of("title", "Second", "visible", false)), 201).get("id").asLong();
    createSection(second, "Pic", docWithImage(noAlt.getId()));
    assertThat(errorFields(json(send("POST", PAGES + "/" + id + "/publish", editor, null), 400))).contains("media." + noAlt.getId());
  }

  @Test
  void publishingNeedsAcknowledgementWhenTheTextHasClaimTerms() {
    long id = createPage("/claims");
    long tab = firstTabId(id);
    JsonNode saved = createSection(tab, "Clinical results", doc("The method is non-invasive."));
    long sectionId = saved.get("section").get("id").asLong();
    assertThat(saved.get("warnings")).hasSize(2);
    assertThat(values(saved.get("warnings"), "term")).containsExactlyInAnyOrder("clinical", "non-invasive");
    assertThat(values(saved.get("warnings"), "field")).containsExactlyInAnyOrder("heading", "body");
    assertThat(saved.get("warnings").get(0).get("sectionId").asLong()).isEqualTo(sectionId);

    assertThat(values(get(PAGES + "/" + id).get("warnings"), "term")).containsExactlyInAnyOrder("clinical", "non-invasive");

    JsonNode refused = json(send("POST", PAGES + "/" + id + "/publish", editor, null), 400);
    assertThat(errorFields(refused)).containsExactly("acknowledgeClaims");
    assertThat(refused.get("errors").get(0).get("message").asString()).contains("clinical").contains("non-invasive");
    json(send("POST", PAGES + "/" + id + "/publish", editor, Map.of("acknowledgeClaims", false)), 400);
    assertThat(pageRepo.findById(id).block().getState()).isEqualTo(PageState.DRAFT);

    JsonNode published = json(send("POST", PAGES + "/" + id + "/publish", editor, Map.of("acknowledgeClaims", true)), 200);
    assertThat(published.get("page").get("state").asString()).isEqualTo("PUBLISHED");
    assertThat(published.get("warnings")).hasSize(2);
    AuditLog audit = auditFor(AuditActions.PAGE).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.PUBLISH);
    assertThat(audit.getDetail()).contains("DRAFT -> PUBLISHED").contains("clinical (heading of section " + sectionId + ")").contains("non-invasive (body");
  }

  @Test
  void aClaimTermInHiddenTextDoesNotBlockPublishing() {
    long id = createPage("/hidden-claim");
    long tab = firstTabId(id);
    long section = createSection(tab, "Patent", doc("Text")).get("section").get("id").asLong();
    json(send("PUT", "/api/v1/admin/sections/" + section, editor,
        Map.of("version", 0, "heading", "Patent", "body", doc("Text"), "visible", false)), 200);
    assertThat(get(PAGES + "/" + id).get("warnings")).isEmpty();
    json(send("POST", PAGES + "/" + id + "/publish", editor, null), 200);
  }

  @Test
  void aTitleClaimBlocksPublishingAGroupToo() {
    JsonNode saved = json(send("POST", PAGES, editor, withKind(pageBody("/grp", "Validated results"), "GROUP")), 201);
    long id = saved.get("page").get("id").asLong();
    json(send("POST", PAGES + "/" + id + "/publish", editor, null), 400);
    json(send("POST", PAGES + "/" + id + "/publish", editor, Map.of("acknowledgeClaims", true)), 200);
  }

  // ---- delete ----

  @Test
  void deletingAPageRemovesItsTabsAndSections() {
    Media image = saveMedia("e".repeat(32) + ".png", "Alt");
    long id = createPage("/gone");
    long tab = firstTabId(id);
    createSection(tab, "One", docWithImage(image.getId()));
    json(send("POST", PAGES + "/" + id + "/tabs", editor, Map.of("title", "Other")), 201);
    assertThat(tabRepo.countByPageId(id).block()).isEqualTo(2);

    send("DELETE", PAGES + "/" + id, admin, null).expectStatus().isNoContent();
    assertThat(pageRepo.findById(id).block()).isNull();
    assertThat(tabRepo.count().block()).isZero();
    assertThat(sectionRepo.count().block()).isZero();
    assertThat(usageRepo.isUsed(image.getId()).block()).isFalse();
    assertThat(mediaRepo.findById(image.getId()).block()).isNotNull(); // the image stays in the library
    AuditLog audit = auditFor(AuditActions.PAGE).getLast();
    assertThat(audit.getAction()).isEqualTo(AuditActions.DELETE);
    assertThat(audit.getUserId()).isEqualTo(adminId);
    send("DELETE", PAGES + "/" + id, admin, null).expectStatus().isNotFound();
  }

  // ---- small helpers ----

  private static Map<String, Object> with(Map<String, Object> map, String key, Object value) {
    map.put(key, value);
    return map;
  }

  private static Map<String, Object> withoutKey(Map<String, Object> map, String key) {
    map.remove(key);
    return map;
  }

  private static Map<String, Object> withKind(Map<String, Object> map, String kind) {
    return with(map, "kind", kind);
  }
}
