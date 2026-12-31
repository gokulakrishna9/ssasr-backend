package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.media.Media;
import com.ssasr.cms.testsupport.Json;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Layout spec, Requirement 11 and 18.3, 18.11: component sections through the admin and public API. */
class ComponentApiTest extends ContentApiTest {
  private long pageId;
  private long tabId;
  private Media lab;
  private Media garden;

  @BeforeEach
  void pageWithImages() {
    pageId = createPage("/gallery-test");
    tabId = firstTabId(pageId);
    lab = cleared(saveMedia("a".repeat(32) + ".png", "The lab"));
    garden = saveMedia("b".repeat(32) + ".png", "The garden"); // not cleared
  }

  private Media cleared(Media m) {
    m.setCopyrightCleared(true);
    return mediaRepo.save(m).block();
  }

  private static JsonNode carousel(String slides) {
    return Json.of("{'preset':'GALLERY','autoplay':true,'intervalSeconds':5,'slides':" + slides + "}");
  }

  private Map<String, Object> componentBody(String type, JsonNode config) {
    Map<String, Object> component = new HashMap<>();
    component.put("type", type);
    component.put("config", config);
    Map<String, Object> body = new HashMap<>();
    body.put("heading", "Pictures");
    body.put("component", component);
    return body;
  }

  private JsonNode createComponent(JsonNode config, int status) {
    return json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, componentBody("CAROUSEL", config)), status);
  }

  private static List<String> errorFields(JsonNode problem) {
    List<String> fields = new ArrayList<>();
    problem.get("errors").forEach(e -> fields.add(e.get("field").stringValue()));
    return fields;
  }

  private JsonNode served(String path) {
    return web.get().uri(b -> b.path("/api/v1/pages").queryParam("path", path).build()).exchange()
        .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  @Test
  void createsACarouselSectionAndStoresItsNormalisedConfiguration() {
    JsonNode created = createComponent(carousel("[{'image':" + lab.getId() + ",'caption':'  Inside the lab '},{'image':" + garden.getId() + "}]"), 201);
    JsonNode section = created.get("section");
    assertThat(section.get("kind").stringValue()).isEqualTo("COMPONENT");
    assertThat(section.get("body").isNull()).isTrue();
    assertThat(section.get("component").get("type").stringValue()).isEqualTo("CAROUSEL");
    assertThat(section.get("component").get("config").get("slides").get(0).get("caption").stringValue()).isEqualTo("Inside the lab");

    PageSection stored = sectionRepo.findById(section.get("id").asLong()).block();
    assertThat(stored.getKind()).isEqualTo(SectionKind.COMPONENT);
    assertThat(stored.getBody()).isNull();
    assertThat(stored.getComponentConfig()).startsWith("{\"preset\":\"GALLERY\",\"autoplay\":true,\"intervalSeconds\":5,\"slides\":");
    assertThat(usageRepo.mediaIdsOfSection(stored.getId()).collectList().block()).containsExactly(lab.getId(), garden.getId());
    assertThat(auditFor("SECTION").get(0).getDetail()).isEqualTo("tab " + tabId + " TOP component CAROUSEL");
  }

  @Test
  void refusesABadConfigurationWithThePathOfTheField() {
    assertThat(errorFields(createComponent(carousel("[{'image':" + lab.getId() + ",'caption':42}]"), 400)))
        .containsExactly("component.config.slides[0].caption");
    assertThat(errorFields(createComponent(carousel("[{'image':999999}]"), 400))).containsExactly("component.config.slides[0].image");
    assertThat(errorFields(createComponent(Json.of("{'preset':'HERO','autoplay':false,'intervalSeconds':5,'slides':[{'image':" + lab.getId() + "}]}"), 400)))
        .containsExactly("component.config.intervalSeconds");
    assertThat(errorFields(json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, componentBody("CHART", carousel("[]"))), 400)))
        .containsExactly("component.type");
    assertThat(sectionRepo.countByTabId(tabId).block()).isZero();
  }

  @Test
  void refusesAConfigurationOver256Kilobytes() {
    String big = "x".repeat(300 * 1024);
    JsonNode config = Json.of("{'preset':'HERO','autoplay':true,'slides':[{'image':" + lab.getId() + ",'caption':'" + big + "'}]}");
    assertThat(errorFields(createComponent(config, 400))).containsExactly("component.config");
  }

  @Test
  void aSectionIsEitherTextOrAComponent() {
    Map<String, Object> both = componentBody("CAROUSEL", carousel("[{'image':" + lab.getId() + "}]"));
    both.put("body", doc("Text"));
    assertThat(errorFields(json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, both), 400))).containsExactly("body");
    Map<String, Object> neither = new HashMap<>();
    neither.put("heading", "Empty");
    assertThat(errorFields(json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, neither), 400))).containsExactly("body");
  }

  @Test
  void theKindAndTypeOfASectionCannotChangeOnUpdate() {
    long componentId = createComponent(carousel("[{'image':" + lab.getId() + "}]"), 201).get("section").get("id").asLong();
    long textId = createSectionId(tabId, "Words");

    Map<String, Object> toText = new HashMap<>();
    toText.put("version", 0);
    toText.put("visible", true);
    toText.put("body", doc("Now text"));
    assertThat(errorFields(json(send("PUT", "/api/v1/admin/sections/" + componentId, editor, toText), 400))).containsExactly("kind");

    Map<String, Object> toComponent = componentBody("CAROUSEL", carousel("[{'image':" + lab.getId() + "}]"));
    toComponent.put("version", 0);
    toComponent.put("visible", true);
    assertThat(errorFields(json(send("PUT", "/api/v1/admin/sections/" + textId, editor, toComponent), 400))).containsExactly("kind");

    Map<String, Object> otherType = componentBody("CHART", carousel("[{'image':" + lab.getId() + "}]"));
    otherType.put("version", 0);
    otherType.put("visible", true);
    assertThat(errorFields(json(send("PUT", "/api/v1/admin/sections/" + componentId, editor, otherType), 400))).containsExactly("component.type");
  }

  @Test
  void updatesTheConfigurationAndKeepsSectionMediaInStep() {
    long id = createComponent(carousel("[{'image':" + lab.getId() + "},{'image':" + garden.getId() + "}]"), 201).get("section").get("id").asLong();
    Map<String, Object> component = new HashMap<>();
    component.put("config", carousel("[{'image':" + lab.getId() + ",'caption':'Only the lab'}]"));
    Map<String, Object> body = new HashMap<>();
    body.put("version", 0);
    body.put("visible", true);
    body.put("heading", "Pictures");
    body.put("component", component);
    JsonNode saved = json(send("PUT", "/api/v1/admin/sections/" + id, editor, body), 200).get("section");
    assertThat(saved.get("version").asLong()).isEqualTo(1);
    assertThat(saved.get("component").get("config").get("slides")).hasSize(1);
    assertThat(usageRepo.mediaIdsOfSection(id).collectList().block()).containsExactly(lab.getId());
    assertThat(auditFor("SECTION").get(1).getDetail()).isEqualTo("changed component");
  }

  @Test
  void warnsAboutClaimTermsInTheTextsVisitorsRead() {
    JsonNode created = createComponent(carousel("[{'image':" + lab.getId() + ",'caption':'A clinical trial'},{'image':" + lab.getId() + ",'caption':'Our patent'}]"), 201);
    List<String> terms = new ArrayList<>();
    created.get("warnings").forEach(w -> terms.add(w.get("term").stringValue() + "/" + w.get("field").stringValue()));
    assertThat(terms).containsExactlyInAnyOrder("clinical/body", "patent/body");
    // the page's warnings include them too
    List<String> pageTerms = new ArrayList<>();
    get("/api/v1/admin/pages/" + pageId).get("warnings").forEach(w -> pageTerms.add(w.get("term").stringValue()));
    assertThat(pageTerms).contains("clinical", "patent");
  }

  @Test
  void publishingChecksTheAltTextOfCarouselImages() {
    Media noAlt = cleared(saveMedia("c".repeat(32) + ".png", null));
    createComponent(carousel("[{'image':" + noAlt.getId() + "}]"), 201);
    JsonNode problem = json(send("POST", "/api/v1/admin/pages/" + pageId + "/publish", editor, null), 400);
    assertThat(errorFields(problem)).containsExactly("media." + noAlt.getId());
  }

  // ---- the VIDEO component (layout spec, Requirements 12.4, 12.6, 12.7) ----

  private Media video(String title, boolean cleared, Long poster) {
    Media m = com.ssasr.cms.testsupport.Fixtures.media("d".repeat(31) + (title == null ? "0" : "1") + ".mp4");
    m.setContentType("video/mp4");
    m.setKind(com.ssasr.cms.media.MediaKind.VIDEO);
    m.setWidth(null);
    m.setHeight(null);
    m.setTitle(title);
    m.setCopyrightCleared(cleared);
    m.setPosterMediaId(poster);
    return mediaRepo.save(m).block();
  }

  private JsonNode createVideo(long mediaId, int status) {
    JsonNode config = Json.of("{'video':" + mediaId + ",'autoplay':true,'loop':false}");
    return json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, componentBody("VIDEO", config)), status);
  }

  @Test
  void aVideoComponentTakesOnlyAVideo() {
    assertThat(errorFields(createVideo(lab.getId(), 400))).containsExactly("component.config.video");
    assertThat(createVideo(video("Lab tour", false, null).getId(), 201).get("section").get("component").get("type").stringValue()).isEqualTo("VIDEO");
  }

  @Test
  void publishingNeedsATitleForEveryVideoOnThePage() {
    Media untitled = video(null, true, null);
    createVideo(untitled.getId(), 201);
    JsonNode problem = json(send("POST", "/api/v1/admin/pages/" + pageId + "/publish", editor, null), 400);
    assertThat(errorFields(problem)).containsExactly("media." + untitled.getId());
    assertThat(problem.get("errors").get(0).get("message").stringValue()).isEqualTo("Video " + untitled.getId() + " has no title");
  }

  @Test
  void visitorsGetAClearedVideoWithItsTitleAndClearedPosterAndNullOtherwise() {
    Media shown = video("Lab tour", true, lab.getId());
    createVideo(shown.getId(), 201);
    json(send("POST", "/api/v1/admin/pages/" + pageId + "/publish", editor, null), 200);
    JsonNode config = served("/gallery-test").get("tabs").get(0).get("sections").get(0).get("component").get("config");
    assertThat(config.get("autoplay").booleanValue()).isTrue();
    JsonNode v = config.get("video");
    assertThat(v.get("kind").stringValue()).isEqualTo("VIDEO");
    assertThat(v.get("src").stringValue()).isEqualTo("/api/v1/media/" + shown.getId());
    assertThat(v.get("title").stringValue()).isEqualTo("Lab tour");
    assertThat(v.get("poster").stringValue()).isEqualTo("/api/v1/media/" + lab.getId());

    // withdrawn: the section stays, with no video, so the website shows "Video missing"
    shown.setCopyrightCleared(false);
    mediaRepo.save(shown).block();
    pageRepo.touch(pageId, NOW_UTC.plusMinutes(1)).block();
    JsonNode after = served("/gallery-test").get("tabs").get(0).get("sections").get(0).get("component").get("config");
    assertThat(after.get("video").isNull()).isTrue();
  }

  // ---- PDF and DATA_TABLE (layout spec, Requirements 13.5, 13.13, 13.15, 13.16) ----

  private Media document(String title, boolean cleared) {
    Media m = com.ssasr.cms.testsupport.Fixtures.media("f".repeat(31) + (title == null ? "0" : "1") + ".pdf");
    m.setContentType("application/pdf");
    m.setKind(com.ssasr.cms.media.MediaKind.DOCUMENT);
    m.setWidth(null);
    m.setHeight(null);
    m.setTitle(title);
    m.setCopyrightCleared(cleared);
    return mediaRepo.save(m).block();
  }

  private JsonNode createPdf(long mediaId, int status) {
    JsonNode config = Json.of("{'document':" + mediaId + ",'height':'MEDIUM'}");
    return json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, componentBody("PDF", config)), status);
  }

  @Test
  void aPdfComponentTakesOnlyADocumentAndPublishingNeedsItsTitle() {
    assertThat(errorFields(createPdf(lab.getId(), 400))).containsExactly("component.config.document");
    Media untitled = document(null, true);
    createPdf(untitled.getId(), 201);
    JsonNode problem = json(send("POST", "/api/v1/admin/pages/" + pageId + "/publish", editor, null), 400);
    assertThat(problem.get("errors").get(0).get("message").stringValue()).isEqualTo("Document " + untitled.getId() + " has no title");
  }

  @Test
  void visitorsGetAClearedDocumentAndNullOtherwise() {
    Media report = document("Annual report", true);
    createPdf(report.getId(), 201);
    json(send("POST", "/api/v1/admin/pages/" + pageId + "/publish", editor, null), 200);
    JsonNode config = served("/gallery-test").get("tabs").get(0).get("sections").get(0).get("component").get("config");
    assertThat(config.get("height").stringValue()).isEqualTo("MEDIUM");
    assertThat(config.get("document").get("src").stringValue()).isEqualTo("/api/v1/media/" + report.getId());
    assertThat(config.get("document").get("title").stringValue()).isEqualTo("Annual report");

    report.setCopyrightCleared(false);
    mediaRepo.save(report).block();
    pageRepo.touch(pageId, NOW_UTC.plusMinutes(1)).block();
    assertThat(served("/gallery-test").get("tabs").get(0).get("sections").get(0).get("component").get("config").get("document").isNull()).isTrue();
  }

  @Test
  void aDataTableIsCheckedAndItsTextGoesToTheClaimCheck() {
    JsonNode table = Json.of("{'caption':'Instruments','columns':[{'name':'Name','kind':'text','shown':true},{'name':'Count','kind':'number','shown':true}],"
        + "'rows':[['PMT, a clinical grade detector',2],['Dark box',null]]}");
    JsonNode created = json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, componentBody("DATA_TABLE", table)), 201);
    List<String> terms = new ArrayList<>();
    created.get("warnings").forEach(w -> terms.add(w.get("term").stringValue()));
    assertThat(terms).containsExactly("clinical");

    JsonNode uneven = Json.of("{'columns':[{'name':'Name','kind':'text','shown':true}],'rows':[['a','b']]}");
    assertThat(errorFields(json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, componentBody("DATA_TABLE", uneven)), 400)))
        .containsExactly("component.config.rows[0]");
    JsonNode wrongKind = Json.of("{'columns':[{'name':'Count','kind':'number','shown':true}],'rows':[['twelve']]}");
    assertThat(errorFields(json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, componentBody("DATA_TABLE", wrongKind)), 400)))
        .containsExactly("component.config.rows[0][0]");
  }

  @Test
  void visitorsGetClearedImagesOnlyAndASectionWithNothingToShowIsLeftOut() {
    createSectionId(tabId, "Words");
    createComponent(carousel("[{'image':" + garden.getId() + ",'caption':'Hidden'},{'image':" + lab.getId() + ",'caption':'Shown'}]"), 201);
    Map<String, Object> onlyUncleared = componentBody("CAROUSEL", carousel("[{'image':" + garden.getId() + "}]"));
    json(send("POST", "/api/v1/admin/tabs/" + tabId + "/sections", editor, onlyUncleared), 201);
    json(send("POST", "/api/v1/admin/pages/" + pageId + "/publish", editor, null), 200);

    JsonNode sections = served("/gallery-test").get("tabs").get(0).get("sections");
    assertThat(sections).hasSize(2);
    JsonNode text = sections.get(0);
    assertThat(text.has("kind")).isFalse(); // text sections look as before
    assertThat(text.has("component")).isFalse();
    JsonNode carousel = sections.get(1);
    assertThat(carousel.get("kind").stringValue()).isEqualTo("COMPONENT");
    assertThat(carousel.has("body")).isFalse();
    assertThat(carousel.get("component").get("type").stringValue()).isEqualTo("CAROUSEL");
    JsonNode slides = carousel.get("component").get("config").get("slides");
    assertThat(slides).hasSize(1);
    assertThat(slides.get(0).get("caption").stringValue()).isEqualTo("Shown");
    JsonNode image = slides.get(0).get("image");
    assertThat(image.get("src").stringValue()).isEqualTo("/api/v1/media/" + lab.getId());
    assertThat(image.get("alt").stringValue()).isEqualTo("The lab");
    assertThat(image.get("kind").stringValue()).isEqualTo("IMAGE");
  }
}
