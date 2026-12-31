package com.ssasr.cms.chrome;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.auth.Role;
import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaKind;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.testsupport.ApiTest;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;

/** Layout spec, Requirements 15.1 to 15.8 and 18.5: the header and footer through the admin and public API. */
class SiteChromeApiTest extends ApiTest {
  private static final String ADMIN_URI = "/api/v1/admin/site-chrome";
  private static final String PUBLIC_URI = "/api/v1/site-chrome";

  @Autowired MediaRepository mediaRepo;

  private String editor;
  private String admin;
  private Media logo;
  private Media badge;

  @BeforeEach
  void usersAndImages() {
    editor = accessTokenOf(newUser("editor@example.org", Role.EDITOR));
    admin = accessTokenOf(newUser("admin@example.org", Role.ADMIN));
    logo = image("a", "SSASR logo", true);
    badge = image("b", "Partner badge", true);
  }

  private Media image(String letter, String alt, boolean cleared) {
    Media m = Fixtures.media(letter.repeat(32) + ".png");
    m.setAltText(alt);
    m.setCopyrightCleared(cleared);
    return mediaRepo.save(m).block();
  }

  // ---- calls ----

  private WebTestClient.ResponseSpec send(HttpMethod method, String uri, String token, Object body) {
    WebTestClient.RequestBodySpec spec = web.method(method).uri(uri);
    if (token != null) {
      spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }
    if (body != null) {
      spec.contentType(MediaType.APPLICATION_JSON).bodyValue(body);
    }
    return spec.exchange();
  }

  private JsonNode json(WebTestClient.ResponseSpec response, int status) {
    return response.expectStatus().isEqualTo(status).expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  private JsonNode draft(String token) {
    return json(send(HttpMethod.GET, ADMIN_URI, token, null), 200);
  }

  private WebTestClient.ResponseSpec save(String token, long version, JsonNode content) {
    return send(HttpMethod.PUT, ADMIN_URI, token, Map.of("version", version, "content", content));
  }

  private JsonNode saveOk(String token, JsonNode content) {
    return json(save(token, draft(token).get("version").asLong(), content), 200);
  }

  private WebTestClient.ResponseSpec publish(String token, long version, boolean acknowledge) {
    return send(HttpMethod.POST, ADMIN_URI + "/publish", token, Map.of("version", version, "acknowledgeClaims", acknowledge));
  }

  private EntityExchangeResult<JsonNode> publicAnswer() {
    return web.get().uri(PUBLIC_URI).exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult();
  }

  private static List<String> errorFields(JsonNode problem) {
    List<String> fields = new ArrayList<>();
    problem.get("errors").forEach(e -> fields.add(e.get("field").stringValue()));
    return fields;
  }

  private List<AuditLog> chromeAudit() {
    return auditLog.findAll().filter(r -> "SITE_CHROME".equals(r.getEntityType())).collectList().block();
  }

  // ---- content ----

  private JsonNode content(String header, String footer) {
    return Json.of("{'header':" + header + ",'footer':" + footer + "}");
  }

  private String part(String extras) {
    return "{'logo':{'image':" + logo.getId() + ",'height':'LARGE','visible':true},'title':{'text':'  SSASR  ','visible':true},'extras':" + extras + "}";
  }

  private static String text(String id, String words, boolean visible) {
    return "{'kind':'TEXT','id':'" + id + "','visible':" + visible + ",'text':'" + words + "','style':'SUBTITLE','link':'/contact'}";
  }

  private static String picture(String id, long mediaId) {
    return "{'kind':'IMAGE','id':'" + id + "','visible':true,'image':" + mediaId + ",'height':'SMALL'}";
  }

  private JsonNode sample() {
    return content(part("[" + text("t1", "Since 1998", true) + "," + picture("i1", badge.getId()) + "]"),
        part("[" + text("f1", "Bengaluru", true) + "," + text("f2", "Hidden note", false) + "]"));
  }

  // ---- tests ----

  @Test
  void beforeAnythingIsPublishedTheWebsiteGetsEmptyPartsAndTheDraftIsEmpty() {
    EntityExchangeResult<JsonNode> answer = publicAnswer();
    assertThat(answer.getResponseBody()).isEqualTo(Json.of("{'header':{'extras':[]},'footer':{'extras':[]}}"));
    assertThat(answer.getResponseHeaders().getCacheControl()).isEqualTo("no-cache");
    String etag = answer.getResponseHeaders().getETag();
    assertThat(etag).startsWith("\"");
    web.get().uri(PUBLIC_URI).header(HttpHeaders.IF_NONE_MATCH, etag).exchange().expectStatus().isNotModified();

    JsonNode d = draft(editor);
    assertThat(d.get("version").asLong()).isZero();
    assertThat(d.get("changed").booleanValue()).isFalse();
    assertThat(d.get("publishedAt").isNull()).isTrue();
    assertThat(d.get("content")).isEqualTo(Json.of("{'header':{'extras':[]},'footer':{'extras':[]}}"));
  }

  @Test
  void anEditorSavesTheNormalisedDraftWhichVisitorsDoNotSeeUntilPublished() {
    JsonNode saved = saveOk(editor, sample());
    assertThat(saved.get("version").asLong()).isEqualTo(1);
    assertThat(saved.get("changed").booleanValue()).isTrue();
    assertThat(saved.get("content").get("header").get("title").get("text").stringValue()).isEqualTo("SSASR");
    assertThat(publicAnswer().getResponseBody().get("header").get("extras")).isEmpty();
    assertThat(chromeAudit()).singleElement().satisfies(row -> {
      assertThat(row.getAction()).isEqualTo("UPDATE");
      assertThat(row.getDetail()).isEqualTo("draft: header logo, title, 2 extra items; footer logo, title, 2 extra items");
    });
  }

  @Test
  void publishingServesWhatIsShownWithoutHiddenPartsOrVisibleFlags() {
    saveOk(editor, sample());
    JsonNode published = json(publish(editor, 1, false), 200);
    assertThat(published.get("changed").booleanValue()).isFalse();
    assertThat(published.get("publishedAt").isNull()).isFalse();
    assertThat(published.get("publishedItemIds")).extracting(JsonNode::stringValue).containsExactly("header/t1", "header/i1", "footer/f1", "footer/f2");

    EntityExchangeResult<JsonNode> answer = publicAnswer();
    JsonNode header = answer.getResponseBody().get("header");
    assertThat(header.get("logo").get("height").stringValue()).isEqualTo("LARGE");
    assertThat(header.get("logo").get("image").get("src").stringValue()).isEqualTo("/api/v1/media/" + logo.getId());
    assertThat(header.get("logo").get("image").get("alt").stringValue()).isEqualTo("SSASR logo");
    assertThat(header.get("title")).isEqualTo(Json.of("{'text':'SSASR'}"));
    assertThat(header.get("extras").get(0)).isEqualTo(Json.of("{'kind':'TEXT','id':'t1','text':'Since 1998','style':'SUBTITLE','link':'/contact'}"));
    assertThat(header.get("extras").get(1).get("image").get("alt").stringValue()).isEqualTo("Partner badge");
    JsonNode footer = answer.getResponseBody().get("footer");
    assertThat(footer.get("extras")).hasSize(1); // the hidden note is not served
    assertThat(answer.getResponseBody().toString()).doesNotContain("visible").doesNotContain("Hidden note");
    assertThat(chromeAudit()).extracting(AuditLog::getAction).containsExactly("UPDATE", "PUBLISH");
  }

  @Test
  void hiddenLogoAndTitleAreLeftOutSoTheWebsiteShowsItsOwn() {
    saveOk(editor, content(
        "{'logo':{'image':" + logo.getId() + ",'height':'SMALL','visible':false},'title':{'text':'SSASR','visible':false},'extras':[]}",
        "{'extras':[]}"));
    json(publish(editor, 1, false), 200);
    assertThat(publicAnswer().getResponseBody()).isEqualTo(Json.of("{'header':{'extras':[]},'footer':{'extras':[]}}"));
  }

  @Test
  void anImageThatLosesItsClearanceIsLeftOutAndTheETagMoves() {
    saveOk(editor, sample());
    json(publish(editor, 1, false), 200);
    String before = publicAnswer().getResponseHeaders().getETag();
    logo.setCopyrightCleared(false);
    mediaRepo.save(logo).block();
    badge.setCopyrightCleared(false);
    mediaRepo.save(badge).block();
    EntityExchangeResult<JsonNode> after = publicAnswer();
    assertThat(after.getResponseHeaders().getETag()).isNotEqualTo(before);
    assertThat(after.getResponseBody().get("header").has("logo")).isFalse(); // the website shows its own logo
    assertThat(after.getResponseBody().get("header").get("extras")).hasSize(1); // the badge item is left out
    web.get().uri(PUBLIC_URI).header(HttpHeaders.IF_NONE_MATCH, before).exchange().expectStatus().isOk();
  }

  @Test
  void refusesContentOutsideTheSchemaWithThePathOfTheField() {
    long v = draft(editor).get("version").asLong();
    String five = "[" + text("a", "x", true) + "," + text("b", "x", true) + "," + text("c", "x", true) + "," + text("d", "x", true) + "," + text("e", "x", true) + "]";
    assertThat(errorFields(json(save(editor, v, content(part(five), "{'extras':[]}")), 400))).containsExactly("content.header.extras");
    // the footer takes six items (owner, D-1)
    String seven = "[" + String.join(",", java.util.stream.IntStream.range(0, 7).mapToObj(i -> text("f" + i, "x", true)).toList()) + "]";
    assertThat(errorFields(json(save(editor, v, content("{'extras':[]}", part(seven))), 400))).containsExactly("content.footer.extras");
    String six = "[" + String.join(",", java.util.stream.IntStream.range(0, 6).mapToObj(i -> text("f" + i, "x", true)).toList()) + "]";
    assertThat(json(save(editor, v, content("{'extras':[]}", part(six))), 200).get("content").get("footer").get("extras")).hasSize(6);
    v = draft(editor).get("version").asLong();
    assertThat(errorFields(json(save(editor, v, content(part("[" + text("a", "x".repeat(121), true) + "]"), "{'extras':[]}")), 400)))
        .containsExactly("content.header.extras[0].text");
    assertThat(errorFields(json(save(editor, v, content("{'extras':[]}", "{'extras':[{'kind':'TEXT','id':'a','visible':true,'text':'x','style':'SMALL','link':'javascript:alert(1)'}]}")), 400)))
        .containsExactly("content.footer.extras[0].link");
    assertThat(errorFields(json(save(editor, v, content("{'extras':[],'colour':'red'}", "{'extras':[]}")), 400))).containsExactly("content.header.colour");
    assertThat(errorFields(json(save(editor, v, content("{'extras':[{'kind':'HTML','id':'a','visible':true}]}", "{'extras':[]}")), 400)))
        .containsExactly("content.header.extras[0].kind");
    assertThat(errorFields(json(save(editor, v, content("{'extras':[" + picture("a", 999_999) + "]}", "{'extras':[]}")), 400)))
        .containsExactly("content.header.extras[0].image");
    assertThat(errorFields(json(save(editor, v, content("{'extras':[" + text("a", "x", true) + "," + text("a", "y", true) + "]}", "{'extras':[]}")), 400)))
        .containsExactly("content.header.extras[1].id");
    assertThat(errorFields(json(save(editor, v, content("{'title':{'text':'two\\nlines','visible':true},'extras':[]}", "{'extras':[]}")), 400)))
        .containsExactly("content.header.title.text");
    Media video = Fixtures.media("c".repeat(32) + ".mp4");
    video.setKind(MediaKind.VIDEO);
    video.setContentType("video/mp4");
    long videoId = mediaRepo.save(video).block().getId();
    assertThat(errorFields(json(save(editor, v, content("{'logo':{'image':" + videoId + ",'height':'SMALL','visible':true},'extras':[]}", "{'extras':[]}")), 400)))
        .containsExactly("content.header.logo.image");
    assertThat(draft(editor).get("version").asLong()).isEqualTo(v);
    assertThat(chromeAudit()).hasSize(1); // only the save of six footer items
  }

  @Test
  void aStaleVersionIs409AndOverwritesNothing() {
    saveOk(editor, sample());
    json(save(admin, 0, content("{'extras':[]}", "{'extras':[]}")), 409);
    assertThat(draft(editor).get("content").get("header").get("extras")).hasSize(2);
    json(publish(editor, 0, false), 409);
  }

  @Test
  void onlyAnAdminDeletesAPublishedItemButAnEditorMayRemoveANewOneOrHideAPublishedOne() {
    saveOk(editor, sample());
    json(publish(editor, 1, false), 200);
    // a new item, removed again by the editor
    saveOk(editor, content(part("[" + text("t1", "Since 1998", true) + "," + picture("i1", badge.getId()) + "," + text("n1", "New", true) + "]"),
        part("[" + text("f1", "Bengaluru", true) + "," + text("f2", "Hidden note", false) + "]")));
    saveOk(editor, sample());
    // hiding a published item is a change, not a delete
    saveOk(editor, content(part("[" + text("t1", "Since 1998", false) + "," + picture("i1", badge.getId()) + "]"),
        part("[" + text("f1", "Bengaluru", true) + "," + text("f2", "Hidden note", false) + "]")));
    JsonNode withoutT1 = content(part("[" + picture("i1", badge.getId()) + "]"),
        part("[" + text("f1", "Bengaluru", true) + "," + text("f2", "Hidden note", false) + "]"));
    long v = draft(editor).get("version").asLong();
    json(save(editor, v, withoutT1), 403);
    assertThat(draft(editor).get("content").get("header").get("extras")).hasSize(2);
    json(save(admin, v, withoutT1), 200);
    // once the admin removed it, the editor's next save is not a delete
    saveOk(editor, withoutT1);
    assertThat(chromeAudit().stream().map(AuditLog::getDetail).filter(d -> d.contains("removed"))).containsExactly(
        "draft: header logo, title, 1 extra items; footer logo, title, 2 extra items; removed header/t1");
  }

  @Test
  void publishingNeedsShownImagesClearedWithAltTextAndConfirmedClaims() {
    Media uncleared = image("d", "Undecided", false);
    Media noAlt = image("e", null, true);
    saveOk(editor, content(
        "{'logo':{'image':" + uncleared.getId() + ",'height':'SMALL','visible':true},'extras':[" + picture("i1", noAlt.getId()) + "]}",
        "{'extras':[" + picture("i2", uncleared.getId()).replace("'visible':true", "'visible':false") + "]}"));
    JsonNode refused = json(publish(editor, 1, false), 400);
    assertThat(errorFields(refused)).containsExactly("header.logo.image", "header.extras[0].image");
    assertThat(publicAnswer().getResponseBody().get("header").has("logo")).isFalse();

    JsonNode claims = saveOk(editor, content(
        "{'title':{'text':'A clinical method','visible':true},'extras':[" + text("t1", "Our patent", false) + "]}",
        "{'extras':[" + text("f1", "A patent", true) + "]}"));
    assertThat(claims.get("warnings")).extracting(w -> w.get("term").stringValue() + "@" + w.get("field").stringValue())
        .containsExactly("clinical@header.title.text", "patent@footer.extras[0].text"); // the hidden item is not read
    long v = claims.get("version").asLong();
    assertThat(errorFields(json(publish(editor, v, false), 400))).containsExactly("acknowledgeClaims");
    json(publish(editor, v, true), 200);
    assertThat(publicAnswer().getResponseBody().get("header").get("title").get("text").stringValue()).isEqualTo("A clinical method");
    assertThat(chromeAudit().getLast().getDetail()).endsWith("; claims: clinical (header.title.text), patent (footer.extras[0].text)");
  }

  @Test
  void theAdminScreenNeedsASignInAndTheDraftIsNotPublic() {
    send(HttpMethod.GET, ADMIN_URI, null, null).expectStatus().isUnauthorized();
    send(HttpMethod.PUT, ADMIN_URI, null, Map.of("version", 0, "content", sample())).expectStatus().isUnauthorized();
    send(HttpMethod.POST, ADMIN_URI + "/publish", null, Map.of("version", 0)).expectStatus().isUnauthorized();
    json(send(HttpMethod.PUT, ADMIN_URI, editor, Map.of("content", sample())), 400);
  }
}
