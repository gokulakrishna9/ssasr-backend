package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.media.Media;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;

/** Requirement 5: what a Visitor gets from the public page and navigation endpoints. No request here carries a token. */
class PublicApiTest extends ContentApiTest {
  private static final String ADMIN_PAGES = "/api/v1/admin/pages";

  // ---- helpers ----

  private WebTestClient.ResponseSpec page(String path) {
    return web.get().uri(b -> b.path("/api/v1/pages").queryParam("path", path).build()).exchange();
  }

  private WebTestClient.ResponseSpec pageWithTag(String path, String ifNoneMatch) {
    return web.get().uri(b -> b.path("/api/v1/pages").queryParam("path", path).build())
        .header(HttpHeaders.IF_NONE_MATCH, ifNoneMatch).exchange();
  }

  private JsonNode servedPage(String path) {
    return page(path).expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  private String etagOf(String path) {
    EntityExchangeResult<byte[]> result = page(path).expectStatus().isOk().expectBody().returnResult();
    return result.getResponseHeaders().getETag();
  }

  private WebTestClient.ResponseSpec navigation() {
    return web.get().uri("/api/v1/navigation").exchange();
  }

  private JsonNode servedNavigation() {
    return navigation().expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  private void publish(long pageId) {
    json(send("POST", ADMIN_PAGES + "/" + pageId + "/publish", editor, null), 200);
  }

  /** A published content page with one section. */
  private long publishedPage(String path, String heading) {
    long id = createPage(path);
    createSectionId(firstTabId(id), heading);
    publish(id);
    return id;
  }

  private long pageIn(String path, Long parentId, Integer sortOrder, boolean showInMenu, String kind) {
    Map<String, Object> body = pageBody(path, "Title " + path);
    body.put("kind", kind);
    body.put("showInMenu", showInMenu);
    if (parentId != null) {
      body.put("parentId", parentId);
    }
    if (sortOrder != null) {
      body.put("sortOrder", sortOrder);
    }
    return json(send("POST", ADMIN_PAGES, editor, body), 201).get("page").get("id").asLong();
  }

  private static List<String> texts(JsonNode array, String field) {
    return StreamSupport.stream(array.spliterator(), false).map(n -> n.get(field).asString()).toList();
  }

  // ---- one page ----

  @Test
  void servesAPublishedPageWithItsVisibleTabsAndSectionsInOrder() {
    long id = createPage("/about");
    long main = firstTabId(id);
    long second = json(send("POST", ADMIN_PAGES + "/" + id + "/tabs", editor, Map.of("title", "Second")), 201).get("id").asLong();
    long hiddenTab = json(send("POST", ADMIN_PAGES + "/" + id + "/tabs", editor, Map.of("title", "Hidden", "visible", false)), 201).get("id").asLong();

    createSectionId(main, "Top one");
    Map<String, Object> bottom = new HashMap<>();
    bottom.put("placement", "BOTTOM");
    bottom.put("heading", "Bottom one");
    bottom.put("body", doc("Bottom text"));
    json(send("POST", "/api/v1/admin/tabs/" + main + "/sections", editor, bottom), 201);
    createSectionId(main, "Top two");
    long hiddenSection = createSectionId(main, "Hidden section");
    json(send("PUT", "/api/v1/admin/sections/" + hiddenSection, editor,
        Map.of("version", 0, "heading", "Hidden section", "body", doc("Secret text"), "visible", false)), 200);
    createSectionId(second, "In second");
    createSectionId(hiddenTab, "In hidden tab");
    publish(id);

    JsonNode served = servedPage("/about");
    assertThat(served.get("id").asLong()).isEqualTo(id);
    assertThat(served.get("path").asString()).isEqualTo("/about");
    assertThat(served.get("kind").asString()).isEqualTo("CONTENT");
    assertThat(served.get("title").asString()).isEqualTo("Title of /about");
    assertThat(served.has("redirectTo")).isFalse();
    assertThat(texts(served.get("tabs"), "slug")).containsExactly("main", "second");
    JsonNode sections = served.get("tabs").get(0).get("sections");
    assertThat(texts(sections, "heading")).containsExactly("Top one", "Top two", "Bottom one");
    assertThat(texts(sections, "placement")).containsExactly("TOP", "TOP", "BOTTOM");
    assertThat(sections.get(0).get("body").get("type").asString()).isEqualTo("doc");
    assertThat(served.get("tabs").get(0).get("hasCodeContent").asBoolean()).isFalse();

    String raw = page("/about").expectBody(String.class).returnResult().getResponseBody();
    assertThat(raw).doesNotContain("Secret text").doesNotContain("In hidden tab").doesNotContain("Hidden section");
    assertThat(raw).doesNotContain("version").doesNotContain("updatedBy").doesNotContain("updatedAt").doesNotContain("createdAt")
        .doesNotContain("state").doesNotContain("linkTarget").doesNotContain("visible");
  }

  @Test
  void aTabWithoutVisibleSectionsIsLeftOutUnlessItHasCodeContent() {
    long id = createPage("/tabs");
    long main = firstTabId(id);
    createSectionId(main, "Only section");
    json(send("POST", ADMIN_PAGES + "/" + id + "/tabs", editor, Map.of("title", "Empty")), 201);
    json(send("POST", ADMIN_PAGES + "/" + id + "/tabs", editor, Map.of("title", "Code", "hasCodeContent", true)), 201);
    publish(id);

    JsonNode tabs = servedPage("/tabs").get("tabs");
    assertThat(texts(tabs, "slug")).containsExactly("main", "code");
    assertThat(tabs.get(1).get("hasCodeContent").asBoolean()).isTrue();
    assertThat(tabs.get(1).get("sections")).isEmpty();
  }

  @Test
  void aPageWithNoVisibleContentIsStillServedWithNoTabs() {
    long id = createPage("/blank");
    publish(id);
    assertThat(servedPage("/blank").get("tabs")).isEmpty();
  }

  @Test
  void draftArchivedLinkAndUnknownPathsAreTheSame404() {
    long draft = createPage("/draft");
    long archived = publishedPage("/archived", "A");
    json(send("POST", ADMIN_PAGES + "/" + archived + "/archive", editor, null), 200);
    Map<String, Object> link = new HashMap<>();
    link.put("site", "MAIN");
    link.put("kind", "LINK");
    link.put("title", "Shop");
    link.put("linkTarget", "https://shop.example.org");
    long linkId = json(send("POST", ADMIN_PAGES, editor, link), 201).get("page").get("id").asLong();
    publish(linkId);
    String placeholder = pageRepo.findById(linkId).block().getPath();
    assertThat(draft).isPositive();

    JsonNode first = null;
    for (String path : List.of("/draft", "/archived", placeholder, "/never-existed", "/")) {
      JsonNode problem = page(path).expectStatus().isNotFound().expectBody(JsonNode.class).returnResult().getResponseBody();
      assertThat(problem.get("detail").asString()).isEqualTo("Page not found.");
      assertThat(problem.get("title").asString()).isEqualTo("Not found");
      if (first == null) {
        first = problem;
      }
      assertThat(problem.size()).isEqualTo(first.size());
    }
  }

  @Test
  void anUnpublishedPageStopsBeingServedAtOnce() {
    long id = publishedPage("/going", "A");
    servedPage("/going");
    clock.advance(Duration.ofMinutes(1));
    json(send("POST", ADMIN_PAGES + "/" + id + "/unpublish", editor, null), 200);
    page("/going").expectStatus().isNotFound();
  }

  @Test
  void theAddressIsExactButATrailingSlashIsIgnored() {
    publishedPage("/about", "A");
    page("/About").expectStatus().isNotFound();
    page("/ABOUT").expectStatus().isNotFound();
    assertThat(servedPage("/about/").get("path").asString()).isEqualTo("/about");
    page("about").expectStatus().isNotFound();
    page("").expectStatus().isNotFound();
    page("/" + "a".repeat(300)).expectStatus().isNotFound();
    web.get().uri("/api/v1/pages").exchange().expectStatus().isBadRequest();
  }

  @Test
  void servesTheHomePage() {
    long id = createPage("/");
    createSectionId(firstTabId(id), "Welcome");
    publish(id);
    assertThat(servedPage("/").get("path").asString()).isEqualTo("/");
  }

  // ---- groups ----

  @Test
  void aGroupRedirectsToItsFirstPublishedChild() {
    long group = pageIn("/biophoton/about", null, 0, true, "GROUP");
    long draftFirst = pageIn("/biophoton/about/draft", group, 1, true, "CONTENT");
    long second = pageIn("/biophoton/about/second", group, 2, true, "CONTENT");
    long third = pageIn("/biophoton/about/third", group, 3, true, "CONTENT");
    Map<String, Object> link = new HashMap<>();
    link.put("site", "MAIN");
    link.put("kind", "LINK");
    link.put("title", "Out");
    link.put("linkTarget", "https://example.org");
    link.put("parentId", group);
    link.put("sortOrder", 0);
    long linkId = json(send("POST", ADMIN_PAGES, editor, link), 201).get("page").get("id").asLong();
    assertThat(draftFirst).isPositive();
    publish(group);
    publish(linkId);
    page("/biophoton/about").expectStatus().isNotFound(); // nothing to go to yet: the link does not count, the others are drafts

    publish(third);
    JsonNode served = servedPage("/biophoton/about");
    assertThat(served.get("kind").asString()).isEqualTo("GROUP");
    assertThat(served.get("redirectTo").asString()).isEqualTo("/biophoton/about/third");
    assertThat(served.get("tabs")).isEmpty();

    publish(second);
    assertThat(servedPage("/biophoton/about").get("redirectTo").asString()).isEqualTo("/biophoton/about/second");
  }

  @Test
  void aGroupTagFollowsItsFirstChild() {
    long group = pageIn("/g", null, 0, true, "GROUP");
    long a = pageIn("/g/a", group, 1, true, "CONTENT");
    long b = pageIn("/g/b", group, 2, true, "CONTENT");
    publish(group);
    publish(b);
    String before = etagOf("/g");
    pageWithTag("/g", before).expectStatus().isNotModified();
    clock.advance(Duration.ofMinutes(1));
    publish(a); // a becomes the first published child
    assertThat(etagOf("/g")).isNotEqualTo(before);
    pageWithTag("/g", before).expectStatus().isOk();
  }

  // ---- images ----

  @Test
  void anUnclearedImageIsRemovedAndAClearedOneIsShownWithItsDetails() {
    Media cleared = saveMedia("a".repeat(32) + ".png", "A red square");
    cleared.setCopyrightCleared(true);
    cleared.setCaption("Caption");
    cleared.setCredit("Me");
    mediaRepo.save(cleared).block();
    Media uncleared = saveMedia("b".repeat(32) + ".png", "Hidden picture");

    long id = createPage("/pictures");
    JsonNode body = com.ssasr.cms.testsupport.Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'Before'},"
        + "{'type':'image','attrs':{'mediaId':" + cleared.getId() + "}},{'type':'image','attrs':{'mediaId':" + uncleared.getId() + "}}]}]}");
    createSection(firstTabId(id), "Pics", body);
    publish(id);

    String raw = page("/pictures").expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
    assertThat(raw).doesNotContain("mediaId").doesNotContain("Hidden picture").doesNotContain("/api/v1/media/" + uncleared.getId());
    JsonNode content = servedPage("/pictures").get("tabs").get(0).get("sections").get(0).get("body").get("content").get(0).get("content");
    assertThat(content).hasSize(2);
    JsonNode image = content.get(1);
    assertThat(image.get("type").asString()).isEqualTo("image");
    assertThat(image.get("attrs").get("src").asString()).isEqualTo("/api/v1/media/" + cleared.getId());
    assertThat(image.get("attrs").get("alt").asString()).isEqualTo("A red square");
    assertThat(image.get("attrs").get("caption").asString()).isEqualTo("Caption");
    assertThat(image.get("attrs").get("credit").asString()).isEqualTo("Me");
    assertThat(image.get("attrs").get("width").asInt()).isEqualTo(100);
  }

  @Test
  void clearingAnImageChangesTheTagOfThePagesThatUseIt() {
    Media image = saveMedia("c".repeat(32) + ".png", "Alt");
    long id = createPage("/uses-image");
    createSection(firstTabId(id), "P", docWithImage(image.getId()));
    publishedPage("/other-page", "No image");
    publish(id);
    String usingBefore = etagOf("/uses-image");
    String otherBefore = etagOf("/other-page");

    clock.advance(Duration.ofMinutes(1));
    json(send("PUT", "/api/v1/admin/media/" + image.getId() + "/copyright", admin,
        Map.of("version", image.getVersion(), "cleared", true)), 200);

    assertThat(etagOf("/uses-image")).isNotEqualTo(usingBefore);
    assertThat(etagOf("/other-page")).isEqualTo(otherBefore);
    pageWithTag("/uses-image", usingBefore).expectStatus().isOk();
    assertThat(servedPage("/uses-image").get("tabs").get(0).get("sections").get(0).get("body").get("content").get(0).get("content").get(0)
        .get("attrs").get("src").asString()).isEqualTo("/api/v1/media/" + image.getId());
  }

  // ---- cache headers ----

  @Test
  void sendsAnETagAndAShortPublicCache() {
    long id = publishedPage("/cached", "A");
    var headers = page("/cached").expectStatus().isOk().expectBody().returnResult().getResponseHeaders();
    long millis = pageRepo.findById(id).block().getUpdatedAt().toInstant(java.time.ZoneOffset.UTC).toEpochMilli();
    assertThat(headers.getETag()).isEqualTo("W/\"" + id + "-" + millis + "\"");
    assertThat(headers.getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("public, max-age=60");
    assertThat(headers.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
  }

  @Test
  void aMatchingIfNoneMatchGives304WithNoBody() {
    publishedPage("/cached", "A");
    String etag = etagOf("/cached");
    for (String header : List.of(etag, etag.substring(2), "\"zzz\", " + etag, "*")) {
      var result = pageWithTag("/cached", header).expectStatus().isNotModified().expectBody().isEmpty();
      assertThat(result).isNotNull();
    }
    var headers = pageWithTag("/cached", etag).expectStatus().isNotModified().expectBody().returnResult().getResponseHeaders();
    assertThat(headers.getETag()).isEqualTo(etag);
    assertThat(headers.getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("public, max-age=60");
    pageWithTag("/cached", "W/\"1-1\"").expectStatus().isOk();
  }

  @Test
  void aChangeToASectionTabOrTitleChangesTheTag() {
    long id = publishedPage("/changing", "A");
    long tab = firstTabId(id);
    long section = get(ADMIN_PAGES + "/" + id).get("tabs").get(0).get("sections").get(0).get("id").asLong();
    String tag = etagOf("/changing");

    clock.advance(Duration.ofMinutes(1));
    json(send("PUT", "/api/v1/admin/sections/" + section, editor,
        Map.of("version", 0, "heading", "A", "body", doc("New words"), "visible", true)), 200);
    String afterSection = etagOf("/changing");
    assertThat(afterSection).isNotEqualTo(tag);
    pageWithTag("/changing", tag).expectStatus().isOk();
    assertThat(servedPage("/changing").toString()).contains("New words");

    clock.advance(Duration.ofMinutes(1));
    json(send("PUT", "/api/v1/admin/tabs/" + tab, editor, Map.of("version", 0, "title", "Renamed", "slug", "main", "visible", true,
        "hasCodeContent", false)), 200);
    String afterTab = etagOf("/changing");
    assertThat(afterTab).isNotEqualTo(afterSection);

    clock.advance(Duration.ofMinutes(1));
    Map<String, Object> update = new HashMap<>();
    update.put("version", 1);
    update.put("site", "MAIN");
    update.put("path", "/changing");
    update.put("title", "A new title");
    update.put("menuLabel", "A new title");
    update.put("showInMenu", true);
    update.put("sortOrder", 0);
    json(send("PUT", ADMIN_PAGES + "/" + id, editor, update), 200);
    assertThat(etagOf("/changing")).isNotEqualTo(afterTab);
    assertThat(servedPage("/changing").get("title").asString()).isEqualTo("A new title");
  }

  @Test
  void errorsAreNotCached() {
    var headers = page("/missing").expectStatus().isNotFound().expectBody().returnResult().getResponseHeaders();
    assertThat(headers.getFirst(HttpHeaders.CACHE_CONTROL)).isNotEqualTo("public, max-age=60");
    assertThat(headers.getETag()).isNull();
  }

  // ---- navigation ----

  @Test
  void theMenuIsATreeInSortOrder() {
    long about = pageIn("/about", null, 20, true, "GROUP");
    long home = pageIn("/", null, 10, true, "CONTENT");
    long history = pageIn("/about/history", about, 20, true, "CONTENT");
    long team = pageIn("/about/team", about, 10, true, "CONTENT");
    long deep = pageIn("/about/team/deep", team, 0, true, "CONTENT");
    for (long id : List.of(about, home, history, team, deep)) {
      publish(id);
    }

    JsonNode tree = servedNavigation();
    assertThat(texts(tree, "path")).containsExactly("/", "/about");
    JsonNode aboutNode = tree.get(1);
    assertThat(aboutNode.get("kind").asString()).isEqualTo("GROUP");
    assertThat(aboutNode.get("label").asString()).isEqualTo("Title /about");
    assertThat(texts(aboutNode.get("children"), "path")).containsExactly("/about/team", "/about/history");
    assertThat(texts(aboutNode.get("children").get(0).get("children"), "path")).containsExactly("/about/team/deep");
    assertThat(tree.get(0).get("children")).isEmpty();
    assertThat(tree.get(0).has("linkTarget")).isFalse();
  }

  @Test
  void theMenuListsOnlyPublishedPagesThatAreInTheMenu() {
    long shown = pageIn("/shown", null, 1, true, "CONTENT");
    long notInMenu = pageIn("/not-in-menu", null, 2, false, "CONTENT");
    long draft = pageIn("/draft", null, 3, true, "CONTENT");
    long archived = pageIn("/archived", null, 4, true, "CONTENT");
    publish(shown);
    publish(notInMenu);
    publish(archived);
    json(send("POST", ADMIN_PAGES + "/" + archived + "/archive", editor, null), 200);
    assertThat(draft).isPositive();
    assertThat(texts(servedNavigation(), "path")).containsExactly("/shown");
  }

  @Test
  void aLinkIsInTheMenuWithItsTarget() {
    Map<String, Object> link = new HashMap<>();
    link.put("site", "MAIN");
    link.put("kind", "LINK");
    link.put("title", "Shop");
    link.put("linkTarget", "https://shop.example.org");
    long id = json(send("POST", ADMIN_PAGES, editor, link), 201).get("page").get("id").asLong();
    publish(id);
    JsonNode node = servedNavigation().get(0);
    assertThat(node.get("kind").asString()).isEqualTo("LINK");
    assertThat(node.get("linkTarget").asString()).isEqualTo("https://shop.example.org");
    assertThat(node.get("path").asString()).isEqualTo("/_link/" + id);
  }

  @Test
  void anUnpublishedParentHidesItsWholeSubtree() {
    long parent = pageIn("/parent", null, 0, true, "GROUP");
    long child = pageIn("/parent/child", parent, 0, true, "CONTENT");
    long grandchild = pageIn("/parent/child/grandchild", child, 0, true, "CONTENT");
    for (long id : List.of(parent, child, grandchild)) {
      publish(id);
    }
    assertThat(servedNavigation().get(0).get("children").get(0).get("children")).hasSize(1);

    clock.advance(Duration.ofMinutes(1));
    json(send("POST", ADMIN_PAGES + "/" + parent + "/unpublish", editor, null), 200);
    assertThat(servedNavigation()).isEmpty(); // child and grandchild are still published, but not shown
    servedPage("/parent/child/grandchild").get("path"); // and still served under their own address
  }

  @Test
  void theMenuTagAndCacheHeaders() {
    publish(pageIn("/a", null, 0, true, "CONTENT"));
    var headers = navigation().expectStatus().isOk().expectBody().returnResult().getResponseHeaders();
    String etag = headers.getETag();
    assertThat(etag).startsWith("W/\"nav-1-");
    assertThat(headers.getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("public, max-age=60");

    web.get().uri("/api/v1/navigation").header(HttpHeaders.IF_NONE_MATCH, etag).exchange()
        .expectStatus().isNotModified().expectHeader().valueEquals(HttpHeaders.ETAG, etag).expectBody().isEmpty();
    web.get().uri("/api/v1/navigation").header(HttpHeaders.IF_NONE_MATCH, "W/\"nav-0-0\"").exchange().expectStatus().isOk();

    clock.advance(Duration.ofMinutes(1));
    publish(pageIn("/b", null, 1, true, "CONTENT"));
    var after = navigation().expectStatus().isOk().expectBody().returnResult().getResponseHeaders();
    assertThat(after.getETag()).isNotEqualTo(etag).startsWith("W/\"nav-2-");
    web.get().uri("/api/v1/navigation").header(HttpHeaders.IF_NONE_MATCH, etag).exchange().expectStatus().isOk();
  }

  @Test
  void anEmptyMenuIsAnEmptyList() {
    assertThat(servedNavigation()).isEmpty();
  }

  @Test
  void aPageWriteClearsTheMenuCacheAtOnceAndOtherChangesWaitForTheCacheToExpire() {
    long first = pageIn("/first", null, 0, true, "CONTENT");
    publish(first);
    assertThat(servedNavigation()).hasSize(1); // now cached

    // a change through the API clears the cache
    publish(pageIn("/second", null, 1, true, "CONTENT"));
    assertThat(servedNavigation()).hasSize(2);

    // a change behind the application's back is seen when the 60 seconds are over
    Page direct = publishedFixture("/third");
    pageRepo.save(direct).block();
    assertThat(servedNavigation()).hasSize(2);
    clock.advance(Duration.ofSeconds(59));
    assertThat(servedNavigation()).hasSize(2);
    clock.advance(Duration.ofSeconds(2));
    assertThat(servedNavigation()).hasSize(3);
  }

  private static Page publishedFixture(String path) {
    Page page = com.ssasr.cms.testsupport.Fixtures.page(path);
    page.setState(PageState.PUBLISHED);
    return page;
  }

  @Test
  void deletingAPageRemovesItFromTheMenuAtOnce() {
    long id = pageIn("/short-lived", null, 0, true, "GROUP");
    publish(id);
    assertThat(servedNavigation()).hasSize(1);
    json(send("POST", ADMIN_PAGES + "/" + id + "/unpublish", editor, null), 200);
    send("DELETE", ADMIN_PAGES + "/" + id, admin, null).expectStatus().isNoContent();
    assertThat(servedNavigation()).isEmpty();
  }
}
