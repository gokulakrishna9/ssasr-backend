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
