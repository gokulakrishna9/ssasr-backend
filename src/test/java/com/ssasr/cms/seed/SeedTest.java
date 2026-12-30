package com.ssasr.cms.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.page.Page;
import com.ssasr.cms.page.PageKind;
import com.ssasr.cms.page.PageRepository;
import com.ssasr.cms.page.PageSection;
import com.ssasr.cms.page.PageSectionRepository;
import com.ssasr.cms.page.PageState;
import com.ssasr.cms.page.PageTab;
import com.ssasr.cms.page.PageTabRepository;
import com.ssasr.cms.page.SectionMediaRepository;
import com.ssasr.cms.richtext.RichTextValidator;
import com.ssasr.cms.testsupport.ApiTest;
import com.ssasr.cms.testsupport.Json;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;

/** Requirement 3: the seed that loads today's website text. Runs the real seed files that the generator wrote. */
class SeedTest extends ApiTest {
  @Autowired SeedService seed;
  @Autowired PageRepository pageRepo;
  @Autowired PageTabRepository tabRepo;
  @Autowired PageSectionRepository sectionRepo;
  @Autowired SectionMediaRepository usageRepo;
  @Autowired MediaRepository mediaRepo;

  private SeedModel model;
  private List<String> routes;

  @BeforeEach
  void loadModel() throws IOException {
    model = SeedModel.load();
    JsonNode list = Json.parse(new String(new ClassPathResource("seed/routes.json").getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
    routes = StreamSupport.stream(list.spliterator(), false).map(JsonNode::stringValue).toList();
  }

  private SeedService.Result runSeed() {
    return seed.run().block();
  }

  // ---- the first run ----

  /** Layout spec, Requirement 14.1: the seed marks the 30 pages that keep their built-in layout, and no other. */
  @Test
  void marksThePagesThatKeepTheirBuiltInLayout() {
    runSeed();
    var flagged = pageRepo.findAll().filter(com.ssasr.cms.page.Page::isBuiltInLayout).map(com.ssasr.cms.page.Page::getPath)
        .collectList().block();
    var expected = new java.util.HashSet<>(com.ssasr.cms.page.BuiltInLayout.PATHS);
    expected.addAll(com.ssasr.cms.page.BuiltInLayout.INTERLEAVED);
    assertThat(flagged).containsExactlyInAnyOrderElementsOf(expected);
  }

  @Test
  void createsEveryPageOnAnEmptyDatabase() {
    SeedService.Result result = runSeed();

    long content = model.pages().stream().filter(p -> p.kind().equals("CONTENT")).count();
    assertThat(model.pages().stream().filter(p -> p.kind().equals("GROUP")).count()).isEqualTo(12);
    assertThat(model.pages().stream().filter(p -> p.kind().equals("LINK")).count()).isEqualTo(1);
    assertThat(content).isEqualTo(routes.size());
    assertThat(result.pagesCreated()).isEqualTo(model.pages().size());
    assertThat(result.pagesSkipped()).isZero();
    assertThat(result.mediaCreated()).isEqualTo(model.media().size());
    assertThat(pageRepo.count().block()).isEqualTo(model.pages().size());
    assertThat(pageRepo.findAll().filter(p -> p.getKind() == PageKind.CONTENT).count().block()).isEqualTo(content);
  }

  @Test
  void everyRouteOfTheAppHasAPublishedContentPageWithOneMainTab() {
    runSeed();
    for (String route : routes) {
      Page page = pageRepo.findByPath(route).block();
      assertThat(page).as(route).isNotNull();
      assertThat(page.getKind()).as(route).isEqualTo(PageKind.CONTENT);
      assertThat(page.getState()).as(route).isEqualTo(PageState.PUBLISHED);
      List<PageTab> tabs = tabRepo.findByPageIdOrderBySortOrderAscIdAsc(page.getId()).collectList().block();
      assertThat(tabs).as(route).hasSize(1);
      assertThat(tabs.get(0).getSlug()).isEqualTo("main");
      assertThat(tabs.get(0).getTitle()).isEqualTo("Main");
      assertThat(page.getTitle()).as(route).isNotBlank();
      assertThat(page.getMenuLabel()).as(route).isNotBlank();
    }
  }

  @Test
  void everySectionIsVisibleAndItsBodyPassesTheRichTextRules() {
    runSeed();
    Set<Long> mediaIds = mediaRepo.findAll().map(Media::getId).collect(Collectors.toSet()).block();
    List<PageSection> all = sectionRepo.findAll().collectList().block();
    assertThat(all).isNotEmpty();
    for (PageSection s : all) {
      assertThat(s.isVisible()).isTrue();
      RichTextValidator.Result result = RichTextValidator.check(Json.parse(s.getBody()), mediaIds);
      assertThat(result).as("section %d (%s)", s.getId(), s.getHeading()).isInstanceOf(RichTextValidator.Valid.class);
      assertThat(s.getBody()).doesNotContain("mediaRef");
    }
  }

  @Test
  void groupAndLinkPagesHaveNoTabs() {
    runSeed();
    List<Page> groups = pageRepo.findAll().filter(p -> p.getKind() == PageKind.GROUP).collectList().block();
    assertThat(groups).hasSize(12).allSatisfy(g -> {
      assertThat(g.getState()).isEqualTo(PageState.PUBLISHED);
      assertThat(g.getPath()).startsWith("/biophoton/");
      assertThat(tabRepo.countByPageId(g.getId()).block()).isZero();
    });
    Page link = pageRepo.findAll().filter(p -> p.getKind() == PageKind.LINK).next().block();
    assertThat(link.getPath()).isEqualTo("/_link/" + link.getId());
    assertThat(link.getLinkTarget()).isEqualTo("/current-research");
    assertThat(link.getParentId()).isEqualTo(pageRepo.findByPath("/current-research").block().getId());
    assertThat(tabRepo.countByPageId(link.getId()).block()).isZero();
  }

  @Test
  void theTabOfAPageWithCodeDrivenPartsSaysSo() {
    runSeed();
    Page contact = pageRepo.findByPath("/contact").block();
    assertThat(tabRepo.findByPageIdOrderBySortOrderAscIdAsc(contact.getId()).blockFirst().isHasCodeContent()).isTrue();
    Page about = pageRepo.findByPath("/about").block();
    assertThat(tabRepo.findByPageIdOrderBySortOrderAscIdAsc(about.getId()).blockFirst().isHasCodeContent()).isFalse();
  }

  // ---- what visitors get ----

  @Test
  void thePublicApiServesEveryRouteAndEveryGroupRedirects() {
    runSeed();
    for (String route : routes) {
      web.get().uri(b -> b.path("/api/v1/pages").queryParam("path", route).build()).exchange()
          .expectStatus().isOk()
          .expectBody().jsonPath("$.path").isEqualTo(route).jsonPath("$.kind").isEqualTo("CONTENT");
    }
    for (Page group : pageRepo.findAll().filter(p -> p.getKind() == PageKind.GROUP).collectList().block()) {
      JsonNode body = web.get().uri(b -> b.path("/api/v1/pages").queryParam("path", group.getPath()).build()).exchange()
          .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
      assertThat(body.get("kind").stringValue()).isEqualTo("GROUP");
      assertThat(body.get("redirectTo").stringValue()).startsWith(group.getPath() + "/");
    }
    web.get().uri(b -> b.path("/api/v1/pages").queryParam("path", pageRepo.findAll().filter(p -> p.getKind() == PageKind.LINK).blockFirst().getPath()).build())
        .exchange().expectStatus().isNotFound();
  }

  @Test
  void theMenuHasTheShapeOfTheSite() {
    runSeed();
    JsonNode tree = web.get().uri("/api/v1/navigation").exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
    assertThat(paths(tree)).containsExactly("/", "/about", "/members", "/current-research", "/biophoton", "/contact");
    JsonNode research = tree.get(3);
    assertThat(research.get("children")).hasSize(7);
    JsonNode link = research.get("children").get(6);
    assertThat(link.get("kind").stringValue()).isEqualTo("LINK");
    assertThat(link.get("linkTarget").stringValue()).isEqualTo("/current-research");
    JsonNode biophoton = tree.get(4);
    assertThat(biophoton.get("children")).hasSize(12).allSatisfy(g -> {
      assertThat(g.get("kind").stringValue()).isEqualTo("GROUP");
      assertThat(g.get("children")).isNotEmpty();
    });
    // the gallery is a page of its own that is not in the menu
    assertThat(tree.toString()).doesNotContain("\"/gallery\"");
    web.get().uri(b -> b.path("/api/v1/pages").queryParam("path", "/gallery").build()).exchange().expectStatus().isOk();
  }

  private static List<String> paths(JsonNode nodes) {
    return StreamSupport.stream(nodes.spliterator(), false).map(n -> n.get("path").stringValue()).toList();
  }

  // ---- images ----

  @Test
  void imagesAreStoredWithTheirFilesAndFlags() throws IOException {
    runSeed();
    assertThat(mediaRepo.count().block()).isEqualTo(model.media().size());
    for (SeedModel.SeedMedia seedMedia : model.media()) {
      Media m = mediaRepo.findByFileName(seedMedia.fileName()).block();
      assertThat(m).as(seedMedia.fileName()).isNotNull();
      assertThat(m.isCopyrightCleared()).isEqualTo(seedMedia.copyrightCleared());
      assertThat(m.getAltText()).isEqualTo(seedMedia.altText());
      assertThat(m.getWidth()).isPositive();
      assertThat(m.getHeight()).isPositive();
      assertThat(m.getCreatedBy()).isNull();
      assertThat(Files.readAllBytes(IMAGE_DIR.resolve(m.getFileName()))).isEqualTo(SeedModel.mediaFile(m.getFileName()));
    }
  }

  @Test
  void theSectionsThatShowAnImageRecordIt() {
    runSeed();
    long imageSections = model.pages().stream().flatMap(p -> p.tabs().stream()).flatMap(t -> t.sections().stream())
        .filter(s -> s.body().toString().contains("mediaRef")).count();
    long recorded = sectionRepo.findAll().collectList().block().stream()
        .filter(s -> Boolean.TRUE.equals(usageRepo.mediaIdsOfSection(s.getId()).hasElements().block())).count();
    assertThat(imageSections).isPositive();
    assertThat(recorded).isEqualTo(imageSections);
  }

  // ---- running it again ----

  @Test
  void aSecondRunChangesNothing() {
    runSeed();
    List<Page> before = pageRepo.findAll().collectList().block();
    long sections = sectionRepo.count().block();
    long audits = auditRows().size();

    SeedService.Result again = runSeed();
    assertThat(again.pagesCreated()).isZero();
    assertThat(again.pagesSkipped()).isEqualTo(model.pages().size());
    assertThat(again.mediaCreated()).isZero();
    assertThat(again.mediaSkipped()).isEqualTo(model.media().size());

    List<Page> after = pageRepo.findAll().collectList().block();
    assertThat(after).hasSameSizeAs(before);
    for (Page b : before) {
      Page a = after.stream().filter(p -> p.getId().equals(b.getId())).findFirst().orElseThrow();
      assertThat(a.getVersion()).isEqualTo(b.getVersion());
      assertThat(a.getUpdatedAt()).isEqualTo(b.getUpdatedAt());
      assertThat(a.getPath()).isEqualTo(b.getPath());
    }
    assertThat(sectionRepo.count().block()).isEqualTo(sections);
    assertThat(auditRows()).hasSize((int) audits);
  }

  @Test
  void anEditorsChangeIsNotOverwrittenByARerun() {
    runSeed();
    Page about = pageRepo.findByPath("/about").block();
    about.setTitle("Changed by an editor");
    pageRepo.save(about).block();
    PageSection first = sectionRepo.findAllByPageId(about.getId()).blockFirst();
    first.setBody(com.ssasr.cms.testsupport.Fixtures.doc("Edited text"));
    first.setHeading("Edited heading");
    sectionRepo.save(first).block();
    tabRepo.deleteAll(tabRepo.findByPageIdOrderBySortOrderAscIdAsc(pageRepo.findByPath("/contact").block().getId())).block(); // a tab removed by hand too

    runSeed();

    assertThat(pageRepo.findByPath("/about").block().getTitle()).isEqualTo("Changed by an editor");
    PageSection kept = sectionRepo.findById(first.getId()).block();
    assertThat(kept.getHeading()).isEqualTo("Edited heading");
    assertThat(kept.getBody()).contains("Edited text");
    assertThat(tabRepo.countByPageId(pageRepo.findByPath("/contact").block().getId()).block()).isZero(); // the page exists, so it is left alone
  }

  @Test
  void aDeletedPageIsCreatedAgainAndNothingElseChanges() {
    runSeed();
    Page history = pageRepo.findByPath("/biophoton/about/history").block();
    long historyId = history.getId();
    pageRepo.delete(history).block();
    Set<Long> others = new HashSet<>(pageRepo.findAll().map(Page::getId).collectList().block());

    SeedService.Result result = runSeed();

    assertThat(result.pagesCreated()).isEqualTo(1);
    assertThat(result.pagesSkipped()).isEqualTo(model.pages().size() - 1);
    Page again = pageRepo.findByPath("/biophoton/about/history").block();
    assertThat(again.getId()).isNotEqualTo(historyId);
    assertThat(again.getParentId()).isEqualTo(pageRepo.findByPath("/biophoton/about").block().getId());
    assertThat(pageRepo.findAll().map(Page::getId).collectList().block()).containsAll(others);
  }

  @Test
  void theLinkIsFoundAgainByItsParentAndLabel() {
    runSeed();
    Page link = pageRepo.findAll().filter(p -> p.getKind() == PageKind.LINK).blockFirst();
    runSeed();
    assertThat(pageRepo.findAll().filter(p -> p.getKind() == PageKind.LINK).count().block()).isEqualTo(1);
    assertThat(pageRepo.findById(link.getId()).block().getVersion()).isEqualTo(link.getVersion());
  }

  @Test
  void theSeedTextIsTheRenderedText() {
    runSeed();
    // a sample from the pages as the website shows them today (Requirement 3.7: kept exactly as it is)
    Page about = pageRepo.findByPath("/about").block();
    String all = sectionRepo.findAllByPageId(about.getId()).map(PageSection::getBody).collectList().block().stream().collect(Collectors.joining(" "));
    assertThat(all).contains("Society Reg. No: CBL-S165-2014-15").contains("Registered on 25 September 2014");
    List<String> headings = new ArrayList<>(sectionRepo.findAllByPageId(about.getId()).map(s -> String.valueOf(s.getHeading())).collectList().block());
    assertThat(headings).contains("Motivation");
  }
}
