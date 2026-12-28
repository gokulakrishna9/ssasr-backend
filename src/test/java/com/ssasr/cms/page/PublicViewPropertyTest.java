package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.Json;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import tools.jackson.databind.JsonNode;

/**
 * Feature: ssasr-backend, Properties 9 and 10. The rules that decide what a Visitor sees run here on random data:
 * pages in every state and kind, tabs and sections in every visibility. The rules are pure, so no database is needed.
 */
class PublicViewPropertyTest {
  /** One generated page with its tabs and sections. */
  record Generated(Page page, List<PageTab> tabs, List<PageSection> sections) {}

  /** A generated menu: pages 1..n, each below an earlier page or at the top. */
  record Menu(List<Page> all) {}

  // ---------------------------------------------------------------------------------------------------------------
  // Generators
  // ---------------------------------------------------------------------------------------------------------------

  @Provide
  Arbitrary<Generated> pagesWithContent() {
    return Arbitraries.randomValue(random -> {
      Page page = Fixtures.page("/page");
      page.setId(1L);
      page.setKind(pick(random, PageKind.values()));
      page.setState(pick(random, PageState.values()));
      page.setUpdatedAt(Fixtures.T0.plusSeconds(random.nextInt(1000)));
      List<PageTab> tabs = new ArrayList<>();
      List<PageSection> sections = new ArrayList<>();
      long sectionId = 1;
      int tabCount = random.nextInt(5);
      for (int t = 1; t <= tabCount; t++) {
        PageTab tab = Fixtures.tab(1, "tab-" + t);
        tab.setId((long) t);
        tab.setSortOrder(random.nextInt(4) * 10); // ties on purpose: the id breaks them
        tab.setVisible(random.nextInt(4) != 0);
        tab.setHasCodeContent(random.nextInt(3) == 0);
        tabs.add(tab);
        int sectionCount = random.nextInt(5);
        for (int s = 0; s < sectionCount; s++) {
          PageSection section = Fixtures.section(t, random.nextInt(4) * 10);
          section.setId(sectionId++);
          section.setPlacement(random.nextBoolean() ? Placement.TOP : Placement.BOTTOM);
          section.setVisible(random.nextInt(3) != 0);
          sections.add(section);
        }
      }
      java.util.Collections.shuffle(tabs, random);
      java.util.Collections.shuffle(sections, random);
      return new Generated(page, tabs, sections);
    });
  }

  @Provide
  Arbitrary<Menu> menus() {
    return Arbitraries.randomValue(random -> {
      int count = 1 + random.nextInt(25);
      List<Page> pages = new ArrayList<>();
      for (int id = 1; id <= count; id++) {
        Page page = Fixtures.page("/p" + id);
        page.setId((long) id);
        page.setParentId(id > 1 && random.nextInt(3) != 0 ? (long) (1 + random.nextInt(id - 1)) : null);
        page.setKind(pick(random, PageKind.values()));
        page.setState(random.nextInt(4) == 0 ? pick(random, PageState.values()) : PageState.PUBLISHED);
        page.setShowInMenu(random.nextInt(5) != 0);
        page.setSortOrder(random.nextInt(4)); // many ties
        page.setLinkTarget(page.getKind() == PageKind.LINK ? "/somewhere" : null);
        page.setUpdatedAt(Fixtures.T0.plusSeconds(random.nextInt(1000)));
        pages.add(page);
      }
      java.util.Collections.shuffle(pages, random);
      return new Menu(pages);
    });
  }

  private static <T> T pick(Random random, T[] values) {
    return values[random.nextInt(values.length)];
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Property 9
  // ---------------------------------------------------------------------------------------------------------------

  /**
   * Property 9: for any mix of states, visibility and kinds, the public page response contains only Published,
   * visible, non-LINK content.
   * Validates: Requirements 5.1 to 5.4
   */
  @Property(tries = 1000)
  void publicPageHoldsOnlyPublishedVisibleContent(@ForAll("pagesWithContent") Generated g) {
    boolean expectedServable = g.page().getState() == PageState.PUBLISHED && g.page().getKind() != PageKind.LINK;
    assertThat(PublicPages.servable(g.page())).isEqualTo(expectedServable);

    List<PublicPages.VisibleTab> visible = PublicPages.visibleTabs(g.tabs(), g.sections());
    Map<Long, PageTab> tabsById = new HashMap<>();
    g.tabs().forEach(t -> tabsById.put(t.getId(), t));

    // nothing hidden, nothing empty
    for (PublicPages.VisibleTab v : visible) {
      assertThat(v.tab().isVisible()).as("tab %d visible", v.tab().getId()).isTrue();
      assertThat(!v.sections().isEmpty() || v.tab().isHasCodeContent()).as("tab %d has content", v.tab().getId()).isTrue();
      for (PageSection s : v.sections()) {
        assertThat(s.isVisible()).as("section %d visible", s.getId()).isTrue();
        assertThat(s.getTabId()).isEqualTo(v.tab().getId());
      }
    }

    // nothing visible is lost
    Set<Long> expectedTabs = new HashSet<>();
    for (PageTab t : g.tabs()) {
      boolean hasVisibleSection = g.sections().stream().anyMatch(s -> s.getTabId().equals(t.getId()) && s.isVisible());
      if (t.isVisible() && (hasVisibleSection || t.isHasCodeContent())) {
        expectedTabs.add(t.getId());
      }
    }
    assertThat(visible.stream().map(v -> v.tab().getId()).toList()).containsExactlyInAnyOrderElementsOf(expectedTabs);
    for (PublicPages.VisibleTab v : visible) {
      Set<Long> expectedSections = new HashSet<>();
      g.sections().stream().filter(s -> s.getTabId().equals(v.tab().getId()) && s.isVisible()).forEach(s -> expectedSections.add(s.getId()));
      assertThat(v.sections().stream().map(PageSection::getId).toList()).containsExactlyInAnyOrderElementsOf(expectedSections);
    }

    // order: tabs by position then id; sections TOP before BOTTOM, then position, then id
    assertThat(visible.stream().map(PublicPages.VisibleTab::tab).toList())
        .isSortedAccordingTo(Comparator.comparingInt(PageTab::getSortOrder).thenComparing(PageTab::getId));
    for (PublicPages.VisibleTab v : visible) {
      assertThat(v.sections()).isSortedAccordingTo(Comparator.comparing(PageSection::getPlacement)
          .thenComparingInt(PageSection::getSortOrder).thenComparing(PageSection::getId));
    }

    // what is serialised carries no internal fields
    Map<Long, JsonNode> bodies = new HashMap<>();
    g.sections().forEach(s -> bodies.put(s.getId(), SectionView.parseBody(s.getBody())));
    String json = Json.MAPPER.writeValueAsString(PublicPages.content(g.page(), visible, bodies));
    assertThat(json).doesNotContain("version").doesNotContain("updatedBy").doesNotContain("updatedAt")
        .doesNotContain("createdAt").doesNotContain("state").doesNotContain("linkTarget").doesNotContain("visible");
    JsonNode tree = Json.parse(json);
    int shownSections = visible.stream().mapToInt(v -> v.sections().size()).sum();
    int jsonSections = 0;
    for (JsonNode tab : tree.get("tabs")) {
      jsonSections += tab.get("sections").size();
    }
    assertThat(jsonSections).isEqualTo(shownSections);
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Property 10
  // ---------------------------------------------------------------------------------------------------------------

  /**
   * Property 10: the navigation response contains each shown page once, children follow {@code sort_order}, and no
   * page appears below an unpublished ancestor.
   * Validates: Requirement 5.2
   */
  @Property(tries = 1000)
  void navigationTreeIsComplete_ordered_andHidesSubtrees(@ForAll("menus") Menu menu) {
    // what the query returns: published pages that are in the menu
    List<Page> shown = menu.all().stream().filter(p -> p.getState() == PageState.PUBLISHED && p.isShowInMenu()).toList();
    Map<Long, Page> byId = new HashMap<>();
    menu.all().forEach(p -> byId.put(p.getId(), p));
    Set<Long> shownIds = new HashSet<>();
    shown.forEach(p -> shownIds.add(p.getId()));

    // expected: shown pages whose whole chain of ancestors is shown
    Set<String> expectedPaths = new HashSet<>();
    for (Page p : shown) {
      boolean chainShown = true;
      for (Long up = p.getParentId(); up != null; up = byId.get(up).getParentId()) {
        chainShown &= shownIds.contains(up);
      }
      if (chainShown) {
        expectedPaths.add(p.getPath());
      }
    }

    List<NavNode> tree = NavigationTree.build(shown);
    List<String> seen = new ArrayList<>();
    Map<String, Page> byPath = new HashMap<>();
    menu.all().forEach(p -> byPath.put(p.getPath(), p));
    check(tree, null, byPath, seen);

    assertThat(seen).as("every shown page exactly once").doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(expectedPaths);
  }

  /** Walks the tree: each node sits under its real parent, siblings are in order, a LINK shows its target. */
  private static void check(List<NavNode> nodes, Page parent, Map<String, Page> byPath, List<String> seen) {
    List<Page> pages = nodes.stream().map(n -> byPath.get(n.path())).toList();
    assertThat(pages).isSortedAccordingTo(Comparator.comparingInt(Page::getSortOrder).thenComparing(Page::getId));
    for (NavNode node : nodes) {
      Page page = byPath.get(node.path());
      seen.add(node.path());
      assertThat(page.getParentId()).isEqualTo(parent == null ? null : parent.getId());
      assertThat(page.getState()).isEqualTo(PageState.PUBLISHED);
      assertThat(node.label()).isEqualTo(page.getMenuLabel());
      assertThat(node.kind()).isEqualTo(page.getKind());
      assertThat(node.linkTarget()).isEqualTo(page.getKind() == PageKind.LINK ? page.getLinkTarget() : null);
      check(node.children(), page, byPath, seen);
    }
  }

  /** The tag moves when a page is added, removed or changed, and stays when nothing changed. */
  @Property(tries = 300)
  void navigationTagChangesWithTheShownSet(@ForAll("menus") Menu menu) {
    List<Page> shown = menu.all().stream().filter(p -> p.getState() == PageState.PUBLISHED && p.isShowInMenu()).toList();
    String tag = NavigationTree.etag(shown);
    assertThat(NavigationTree.etag(new ArrayList<>(shown))).isEqualTo(tag);
    if (!shown.isEmpty()) {
      assertThat(NavigationTree.etag(shown.subList(1, shown.size()))).isNotEqualTo(tag);
      Page changed = shown.get(0);
      java.time.LocalDateTime before = changed.getUpdatedAt();
      changed.setUpdatedAt(Fixtures.T0.plusYears(1)); // later than every generated time
      assertThat(NavigationTree.etag(shown)).isNotEqualTo(tag);
      changed.setUpdatedAt(before);
    }
  }
}
