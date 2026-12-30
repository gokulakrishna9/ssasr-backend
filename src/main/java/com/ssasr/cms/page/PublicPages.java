package com.ssasr.cms.page;

import com.ssasr.cms.common.time.Times;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/**
 * The rules for what a Visitor may see of a page (Requirement 5), with no database and no clock so that a property
 * test can feed them any mix of states and visibility. The queries already filter; these rules filter again, so
 * a mistake in one place does not publish hidden content.
 */
public final class PublicPages {
  private PublicPages() {}

  /** A tab with the sections a Visitor may see, in order. */
  public record VisibleTab(PageTab tab, List<PageSection> sections) {}

  /** Only a PUBLISHED page that is not a LINK is served under its path. */
  public static boolean servable(Page page) {
    return page.getState() == PageState.PUBLISHED && page.getKind() != PageKind.LINK;
  }

  /**
   * Visible tabs in tab order. Each has its visible sections, TOP before BOTTOM, then by position. A tab with no
   * visible section is kept only when it has code-driven content (Requirement 5.1).
   */
  public static List<VisibleTab> visibleTabs(List<PageTab> tabs, List<PageSection> sections) {
    Map<Long, List<PageSection>> byTab = new HashMap<>();
    for (PageSection s : sections) {
      if (s.isVisible()) {
        byTab.computeIfAbsent(s.getTabId(), k -> new java.util.ArrayList<>()).add(s);
      }
    }
    Comparator<PageSection> sectionOrder = Comparator.comparing(PageSection::getPlacement)
        .thenComparingInt(PageSection::getSortOrder).thenComparing(PageSection::getId);
    return tabs.stream()
        .filter(PageTab::isVisible)
        .sorted(Comparator.comparingInt(PageTab::getSortOrder).thenComparing(PageTab::getId))
        .map(tab -> new VisibleTab(tab, byTab.getOrDefault(tab.getId(), List.of()).stream().sorted(sectionOrder).toList()))
        .filter(v -> !v.sections().isEmpty() || v.tab().isHasCodeContent())
        .toList();
  }

  /** The public form of a CONTENT page with text sections only. */
  public static PublicPage content(Page page, List<VisibleTab> tabs, Map<Long, JsonNode> bodies) {
    return content(page, tabs, bodies, Map.of());
  }

  /**
   * The public form of a CONTENT page. {@code bodies} maps a text section's id to its body after
   * {@code PublicBodyAssembler}; {@code components} maps a component section's id to its configuration after
   * {@code PublicComponentAssembler}. A component section without an entry is left out (layout spec, Requirement 11.6).
   */
  public static PublicPage content(Page page, List<VisibleTab> tabs, Map<Long, JsonNode> bodies, Map<Long, JsonNode> components) {
    List<PublicPage.PublicTab> publicTabs = tabs.stream().map(v -> new PublicPage.PublicTab(
        v.tab().getSlug(), v.tab().getTitle(), v.tab().isHasCodeContent(), v.tab().getPageTitle(), v.tab().isBuiltInLayout(),
        v.sections().stream()
            .filter(s -> s.getKind() != SectionKind.COMPONENT || components.get(s.getId()) != null)
            .map(s -> s.getKind() == SectionKind.COMPONENT
                ? new PublicPage.PublicSection(s.getId(), s.getPlacement(), s.getHeading(), null, publicLayout(s),
                    SectionKind.COMPONENT, new PublicPage.PublicComponent(s.getComponentType(), components.get(s.getId())))
                : new PublicPage.PublicSection(s.getId(), s.getPlacement(), s.getHeading(), bodies.get(s.getId()), publicLayout(s),
                    null, null))
            .toList())).toList();
    return new PublicPage(page.getId(), page.getPath(), page.getKind(), page.getTitle(), page.getMetaDescription(), null,
        page.getTabStyle(), page.isBuiltInLayout(), publicTabs);
  }

  /** The layout of a section for Visitors, or null for the default (it is left out of the answer). */
  static SectionLayout publicLayout(PageSection s) {
    SectionLayout layout = SectionLayout.of(s);
    return layout.isDefault() ? null : layout;
  }

  /** The public form of a GROUP: no tabs, and the path to go to. */
  public static PublicPage group(Page page, String redirectTo) {
    return new PublicPage(page.getId(), page.getPath(), page.getKind(), page.getTitle(), page.getMetaDescription(), redirectTo,
        page.getTabStyle(), page.isBuiltInLayout(), List.of());
  }

  /** {@code W/"<id>-<epoch millis of updated_at>"}. Every change that alters the output moves {@code updated_at}. */
  public static String etag(Page page) {
    return "W/\"" + page.getId() + "-" + millis(page) + "\"";
  }

  /** A GROUP also changes when its first child does, so the child is part of the tag. */
  public static String etag(Page group, Page child) {
    return "W/\"" + group.getId() + "-" + millis(group) + "-" + child.getId() + "-" + millis(child) + "\"";
  }

  private static long millis(Page page) {
    return Times.instant(page.getUpdatedAt()).toEpochMilli();
  }
}