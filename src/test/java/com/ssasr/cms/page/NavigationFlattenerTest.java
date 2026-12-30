package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.seed.SeedService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Layout spec, Requirement 17.5 to 17.7 and 17.12: the conversion of the seeded third menu level into tabs. */
class NavigationFlattenerTest extends ContentApiTest {

  @Autowired SeedService seed;
  @Autowired NavigationFlattener flattener;
  @Autowired PageRepository pageRepo;
  @Autowired PageTabRepository tabRepo;
  @Autowired PageSectionRepository sectionRepo;

  private static final Set<String> SECTIONS = Set.of("about", "research", "technology", "facilities", "researchers", "publications",
      "translation", "collaborate", "fund-research", "news-and-events", "impact", "contact");

  @Test
  void theSeededSubPagesBecomeTabsOfTheirSectionPages() {
    seed.run().block();
    long sectionsBefore = sectionRepo.count().block();
    // An Editor's change to a sub-page before the conversion is kept: the section moves, it is not copied.
    Page history = pageRepo.findByPath("/biophoton/about/history").block();
    long historyTab = tabRepo.findByPageIdOrderBySortOrderAscIdAsc(history.getId()).blockFirst().getId();
    PageSection edited = sectionRepo.findByTabIdOrderByPlacementAscSortOrderAscIdAsc(historyTab).blockFirst();
    edited.setHeading("Edited before the conversion");
    edited = sectionRepo.save(edited).block();

    NavigationFlattener.Result result = flattener.flatten().block();

    assertThat(result.converted()).isEqualTo(54);
    assertThat(result.parents()).isEqualTo(12);
    assertThat(result.skipped()).isEmpty();
    List<Page> all = pageRepo.findAll().collectList().block();
    Map<Long, Page> byId = all.stream().collect(Collectors.toMap(Page::getId, Function.identity()));
    assertThat(all).allSatisfy(p -> assertThat(p.getParentId() == null || byId.get(p.getParentId()).getParentId() == null)
        .as("%s has no grandparent", p.getPath()).isTrue());
    assertThat(sectionRepo.count().block()).as("no section lost or copied").isEqualTo(sectionsBefore);

    for (String section : SECTIONS) {
      Page page = pageRepo.findByPath("/biophoton/" + section).block();
      assertThat(page.getKind()).as(section).isEqualTo(PageKind.CONTENT);
      assertThat(page.getState()).isEqualTo(PageState.PUBLISHED);
      List<PageTab> tabs = tabRepo.findByPageIdOrderBySortOrderAscIdAsc(page.getId()).collectList().block();
      assertThat(tabs).allSatisfy(t -> assertThat(t.getLegacyPath()).startsWith("/biophoton/" + section + "/"));
      assertThat(tabs).allSatisfy(t -> assertThat(t.getLegacyPath()).endsWith("/" + t.getSlug()));
    }
    Page about = pageRepo.findByPath("/biophoton/about").block();
    List<PageTab> aboutTabs = tabRepo.findByPageIdOrderBySortOrderAscIdAsc(about.getId()).collectList().block();
    assertThat(aboutTabs).extracting(PageTab::getSlug)
        .containsExactly("about-ssasr", "vision-and-mission", "history", "governance", "scientific-advisory", "institutional-partners");
    PageTab historyAsTab = aboutTabs.get(2);
    assertThat(historyAsTab.getTitle()).isEqualTo("History");
    assertThat(historyAsTab.getPageTitle()).isEqualTo(history.getTitle());
    assertThat(historyAsTab.isBuiltInLayout()).isTrue();
    assertThat(aboutTabs.get(0).isBuiltInLayout()).isFalse();
    PageSection moved = sectionRepo.findById(edited.getId()).block();
    assertThat(moved.getTabId()).isEqualTo(historyAsTab.getId());
    assertThat(moved.getHeading()).isEqualTo("Edited before the conversion");
    assertThat(moved.getVersion()).isEqualTo(edited.getVersion());
    assertThat(pageRepo.findByPath("/biophoton/about/history").block()).isNull();

    List<AuditLog> rows = auditFor(AuditActions.PAGE).stream().filter(r -> r.getDetail().startsWith("tab from ")).toList();
    assertThat(rows).hasSize(54);
  }

  @Test
  void aSecondRunAndALaterSeedChangeNothing() {
    seed.run().block();
    flattener.flatten().block();
    long pages = pageRepo.count().block();
    long tabs = tabRepo.count().block();

    assertThat(flattener.flatten().block().converted()).isZero();
    SeedService.Result again = seed.run().block();
    assertThat(again.pagesCreated()).as("the converted sub-pages are not created again").isZero();
    assertThat(pageRepo.count().block()).isEqualTo(pages);
    assertThat(tabRepo.count().block()).isEqualTo(tabs);
  }

  @Test
  void theMenuHasTwoLevelsAndTheSectionPagesShowTheirTabs() {
    seed.run().block();
    flattener.flatten().block();
    JsonNode nav = json(send("GET", "/api/v1/navigation", null, null), 200);
    for (JsonNode top : nav) {
      for (JsonNode child : top.get("children")) {
        assertThat(child.get("children")).as(child.get("path").asString()).isEmpty();
      }
    }
    JsonNode about = json(send("GET", "/api/v1/pages?path=/biophoton/about", null, null), 200);
    assertThat(about.get("kind").asString()).isEqualTo("CONTENT");
    assertThat(about.get("tabs")).hasSize(6);
    JsonNode history = about.get("tabs").get(2);
    assertThat(history.get("slug").asString()).isEqualTo("history");
    assertThat(history.get("pageTitle").asString()).isNotBlank();
    assertThat(history.get("builtInLayout").asBoolean()).isTrue();
    send("GET", "/api/v1/pages?path=/biophoton/about/history", null, null).expectStatus().isNotFound();
  }
}
