package com.ssasr.cms.page;

import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.auth.Role;
import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.testsupport.ApiTest;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.Json;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;

/** Helpers for the page, tab and section API tests: two signed-in users and short calls that return JSON. */
abstract class ContentApiTest extends ApiTest {
  protected static final Instant NOW = Instant.parse("2030-01-01T00:00:00Z");
  protected static final LocalDateTime NOW_UTC = LocalDateTime.of(2030, 1, 1, 0, 0);

  @Autowired protected PageRepository pageRepo;
  @Autowired protected PageTabRepository tabRepo;
  @Autowired protected PageSectionRepository sectionRepo;
  @Autowired protected SectionMediaRepository usageRepo;
  @Autowired protected MediaRepository mediaRepo;

  protected String editor;
  protected String admin;
  protected long editorId;
  protected long adminId;

  @BeforeEach
  void signedInUsers() {
    clock.set(NOW);
    var e = newUser("editor@example.org", Role.EDITOR);
    var a = newUser("admin@example.org", Role.ADMIN);
    editorId = e.getId();
    adminId = a.getId();
    editor = accessTokenOf(e);
    admin = accessTokenOf(a);
  }

  // ---- calls ----

  protected WebTestClient.ResponseSpec send(String method, String uri, String token, Object body) {
    WebTestClient.RequestBodySpec spec = web.method(HttpMethod.valueOf(method)).uri(uri);
    if (token != null) {
      spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }
    if (body != null) {
      spec.contentType(MediaType.APPLICATION_JSON).bodyValue(body);
    }
    return spec.exchange();
  }

  protected JsonNode json(WebTestClient.ResponseSpec response, int status) {
    return response.expectStatus().isEqualTo(status).expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  protected JsonNode get(String uri) {
    return json(send("GET", uri, editor, null), 200);
  }

  // ---- building content ----

  protected static Map<String, Object> pageBody(String path, String title) {
    Map<String, Object> body = new HashMap<>();
    body.put("site", "MAIN");
    body.put("path", path);
    body.put("title", title);
    return body;
  }

  /** Creates a CONTENT page through the API and returns its id. */
  protected long createPage(String path) {
    return json(send("POST", "/api/v1/admin/pages", editor, pageBody(path, "Title of " + path)), 201)
        .get("page").get("id").asLong();
  }

  protected long createGroup(String path, Long parentId) {
    Map<String, Object> body = pageBody(path, "Group " + path);
    body.put("kind", "GROUP");
    if (parentId != null) {
      body.put("parentId", parentId);
    }
    return json(send("POST", "/api/v1/admin/pages", editor, body), 201).get("page").get("id").asLong();
  }

  /** Creates a CONTENT page below {@code parentId} (navigation is one level deep, so the parent is a top-level page). */
  protected long createChild(String path, long parentId) {
    Map<String, Object> body = pageBody(path, "Title of " + path);
    body.put("parentId", parentId);
    return json(send("POST", "/api/v1/admin/pages", editor, body), 201).get("page").get("id").asLong();
  }

  protected long firstTabId(long pageId) {
    return get("/api/v1/admin/pages/" + pageId).get("tabs").get(0).get("id").asLong();
  }

  protected static JsonNode doc(String text) {
    return Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'" + text + "'}]}]}");
  }

  protected static JsonNode docWithImage(long mediaId) {
    return Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'image','attrs':{'mediaId':" + mediaId + "}}]}]}");
  }

  /** Creates a section through the API and returns its JSON ({@code section} and {@code warnings}). */
  protected JsonNode createSection(long tabId, String heading, JsonNode body) {
    Map<String, Object> request = new HashMap<>();
    request.put("heading", heading);
    request.put("body", body);
    return json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, request), 201);
  }

  protected long createSectionId(long tabId, String heading) {
    return createSection(tabId, heading, doc("Text")).get("section").get("id").asLong();
  }

  protected Media saveMedia(String fileName, String altText) {
    Media m = Fixtures.media(fileName);
    m.setAltText(altText);
    return mediaRepo.save(m).block();
  }

  protected LocalDateTime pageUpdatedAt(long pageId) {
    return pageRepo.findById(pageId).block().getUpdatedAt();
  }

  protected List<AuditLog> auditFor(String entityType) {
    return auditRows().stream().filter(r -> entityType.equals(r.getEntityType())).toList();
  }
}
