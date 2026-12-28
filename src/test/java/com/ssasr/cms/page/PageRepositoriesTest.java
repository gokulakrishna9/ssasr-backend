package com.ssasr.cms.page;

import static com.ssasr.cms.testsupport.Fixtures.T0;
import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.MySqlIntegrationTest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import reactor.test.StepVerifier;

class PageRepositoriesTest extends MySqlIntegrationTest {

  @Autowired PageRepository pages;
  @Autowired PageTabRepository tabs;
  @Autowired PageSectionRepository sections;
  @Autowired SectionMediaRepository sectionMedia;
  @Autowired PageSearchRepository search;
  @Autowired MediaRepository media;

  private Page savePage(String path, PageState state) {
    Page p = Fixtures.page(path);
    p.setState(state);
    return pages.save(p).block();
  }

  private Page saveChild(Page parent, String path, PageState state, PageKind kind, int sortOrder) {
    Page p = Fixtures.page(path);
    p.setParentId(parent.getId());
    p.setState(state);
    p.setKind(kind);
    p.setSortOrder(sortOrder);
    return pages.save(p).block();
  }

  // ---- pages ----

  @Test
  void aNewPageGetsAnIdAndVersionZeroAndEnumsRoundTrip() {
    Page p = Fixtures.page("/new");
    p.setSite(Site.BIOPHOTON);
    p.setKind(PageKind.GROUP);
    Page saved = pages.save(p).block();
    assertThat(saved.getId()).isNotNull();
    assertThat(saved.getVersion()).isZero();

    Page read = pages.findById(saved.getId()).block();
    assertThat(read.getSite()).isEqualTo(Site.BIOPHOTON);
    assertThat(read.getKind()).isEqualTo(PageKind.GROUP);
    assertThat(read.getState()).isEqualTo(PageState.DRAFT);
    assertThat(read.isShowInMenu()).isTrue();
  }

  @Test
  void updatingBumpsTheVersionAndAStaleUpdateIsRejectedWithoutOverwriting() {
    Page saved = savePage("/lock", PageState.DRAFT);
    Page a = pages.findById(saved.getId()).block();
    Page b = pages.findById(saved.getId()).block();

    a.setTitle("from A");
    assertThat(pages.save(a).block().getVersion()).isEqualTo(1L);

    b.setTitle("from B, stale");
    StepVerifier.create(pages.save(b)).expectError(OptimisticLockingFailureException.class).verify();

    assertThat(pages.findById(saved.getId()).block().getTitle()).isEqualTo("from A");
  }

  @Test
  void publicLookupFindsOnlyPublishedPages() {
    savePage("/draft", PageState.DRAFT);
    savePage("/archived", PageState.ARCHIVED);
    savePage("/live", PageState.PUBLISHED);

    assertThat(pages.findByPathAndState("/live", PageState.PUBLISHED).block()).isNotNull();
    assertThat(pages.findByPathAndState("/draft", PageState.PUBLISHED).block()).isNull();
    assertThat(pages.findByPathAndState("/archived", PageState.PUBLISHED).block()).isNull();
    assertThat(pages.findByPathAndState("/missing", PageState.PUBLISHED).block()).isNull();
    assertThat(pages.existsByPath("/draft").block()).isTrue();
    assertThat(pages.existsByPath("/missing").block()).isFalse();
  }

  @Test
  void childrenComeInMenuOrder() {
    Page parent = savePage("/menu", PageState.PUBLISHED);
    saveChild(parent, "/menu/c", PageState.PUBLISHED, PageKind.CONTENT, 30);
    saveChild(parent, "/menu/a", PageState.PUBLISHED, PageKind.CONTENT, 10);
    saveChild(parent, "/menu/b", PageState.DRAFT, PageKind.CONTENT, 20);

    assertThat(pages.findByParentIdOrderBySortOrderAscIdAsc(parent.getId()).map(Page::getPath).collectList().block())
        .containsExactly("/menu/a", "/menu/b", "/menu/c");
    assertThat(pages.existsByParentIdAndState(parent.getId(), PageState.PUBLISHED).block()).isTrue();
    assertThat(pages.existsByParentIdAndState(parent.getId(), PageState.ARCHIVED).block()).isFalse();
  }

  @Test
  void aGroupRedirectsToItsFirstPublishedChildThatIsNotALink() {
    Page group = savePage("/group", PageState.PUBLISHED);
    saveChild(group, "/group/draft-first", PageState.DRAFT, PageKind.CONTENT, 10);
    saveChild(group, "/group/link", PageState.PUBLISHED, PageKind.LINK, 20);
    saveChild(group, "/group/second", PageState.PUBLISHED, PageKind.CONTENT, 30);
    saveChild(group, "/group/third", PageState.PUBLISHED, PageKind.CONTENT, 40);

    assertThat(pages.findFirstPublishedChild(group.getId()).block().getPath()).isEqualTo("/group/second");

    Page empty = savePage("/empty-group", PageState.PUBLISHED);
    assertThat(pages.findFirstPublishedChild(empty.getId()).block()).isNull();
  }

  @Test
  void navigationQueryReturnsPublishedMenuPagesOnly() {
    savePage("/shown", PageState.PUBLISHED);
    Page hidden = Fixtures.page("/hidden");
    hidden.setState(PageState.PUBLISHED);
    hidden.setShowInMenu(false);
    pages.save(hidden).block();
    savePage("/draft-menu", PageState.DRAFT);

    assertThat(pages.findByStateAndShowInMenu(PageState.PUBLISHED, true).map(Page::getPath).collectList().block())
        .containsExactly("/shown");
  }

  @Test
  void touchChangesUpdatedAtButNotTheVersion() {
    Page saved = savePage("/touch", PageState.PUBLISHED);
    Page other = savePage("/other", PageState.PUBLISHED);
    LocalDateTime later = T0.plusHours(3);

    assertThat(pages.touch(saved.getId(), later).block()).isEqualTo(1);
    Page read = pages.findById(saved.getId()).block();
    assertThat(read.getUpdatedAt()).isEqualTo(later);
    assertThat(read.getVersion()).isZero();
    assertThat(pages.findById(other.getId()).block().getUpdatedAt()).isEqualTo(T0);

    assertThat(pages.touchAll(List.of(saved.getId(), other.getId()), later.plusHours(1)).block()).isEqualTo(2);
    assertThat(pages.findById(other.getId()).block().getUpdatedAt()).isEqualTo(later.plusHours(1));
  }

  // ---- tabs and sections ----

  private Page pageWithTabs() {
    Page p = savePage("/tabs", PageState.PUBLISHED);
    PageTab second = Fixtures.tab(p.getId(), "second");
    second.setSortOrder(20);
    tabs.save(second).block();
    PageTab first = Fixtures.tab(p.getId(), "first");
    first.setSortOrder(10);
    tabs.save(first).block();
    PageTab hidden = Fixtures.tab(p.getId(), "hidden");
    hidden.setSortOrder(30);
    hidden.setVisible(false);
    tabs.save(hidden).block();
    return p;
  }

  @Test
  void tabsComeInOrderAndCanBeFilteredByVisibility() {
    Page p = pageWithTabs();
    assertThat(tabs.findByPageIdOrderBySortOrderAscIdAsc(p.getId()).map(PageTab::getSlug).collectList().block())
        .containsExactly("first", "second", "hidden");
    assertThat(tabs.findByPageIdAndVisibleOrderBySortOrderAscIdAsc(p.getId(), true).map(PageTab::getSlug).collectList().block())
        .containsExactly("first", "second");
    assertThat(tabs.countByPageId(p.getId()).block()).isEqualTo(3);
    assertThat(tabs.maxSortOrder(p.getId()).block()).isEqualTo(30);
    assertThat(tabs.findByPageIdAndSlug(p.getId(), "second").block().getTitle()).isEqualTo("Tab second");
    assertThat(tabs.existsByPageIdAndSlug(p.getId(), "nope").block()).isFalse();

    Page empty = savePage("/no-tabs", PageState.DRAFT);
    assertThat(tabs.maxSortOrder(empty.getId()).block()).isZero();
  }

  @Test
  void sectionsComeTopBeforeBottomThenBySortOrder() {
    Page p = savePage("/order", PageState.PUBLISHED);
    PageTab t = tabs.save(Fixtures.tab(p.getId(), "main")).block();
    saveSection(t, Placement.BOTTOM, 10, "bottom-10", true);
    saveSection(t, Placement.TOP, 30, "top-30", true);
    saveSection(t, Placement.TOP, 10, "top-10", true);
    saveSection(t, Placement.BOTTOM, 5, "bottom-5", true);

    assertThat(sections.findByTabIdOrderByPlacementAscSortOrderAscIdAsc(t.getId()).map(PageSection::getHeading).collectList().block())
        .containsExactly("top-10", "top-30", "bottom-5", "bottom-10");
    assertThat(sections.findByTabIdAndPlacementOrderBySortOrderAscIdAsc(t.getId(), Placement.BOTTOM).map(PageSection::getHeading).collectList().block())
        .containsExactly("bottom-5", "bottom-10");
    assertThat(sections.countByTabId(t.getId()).block()).isEqualTo(4);
    assertThat(sections.maxSortOrder(t.getId(), Placement.TOP.name()).block()).isEqualTo(30);
    assertThat(sections.maxSortOrder(t.getId(), Placement.BOTTOM.name()).block()).isEqualTo(10);
  }

  @Test
  void aVisitorSeesOnlyVisibleSectionsOfVisibleTabsInPageOrder() {
    Page p = pageWithTabs();
    PageTab first = tabs.findByPageIdAndSlug(p.getId(), "first").block();
    PageTab second = tabs.findByPageIdAndSlug(p.getId(), "second").block();
    PageTab hidden = tabs.findByPageIdAndSlug(p.getId(), "hidden").block();
    saveSection(second, Placement.TOP, 10, "second-top", true);
    saveSection(first, Placement.BOTTOM, 10, "first-bottom", true);
    saveSection(first, Placement.TOP, 10, "first-top", true);
    saveSection(first, Placement.TOP, 20, "first-hidden-section", false);
    saveSection(hidden, Placement.TOP, 10, "in-hidden-tab", true);

    assertThat(sections.findVisibleByPageId(p.getId()).map(PageSection::getHeading).collectList().block())
        .containsExactly("first-top", "first-bottom", "second-top");
    assertThat(sections.findAllByPageId(p.getId()).map(PageSection::getHeading).collectList().block())
        .containsExactly("first-top", "first-hidden-section", "first-bottom", "second-top", "in-hidden-tab");
  }

  @Test
  void sectionVersionsAreChecked() {
    Page p = savePage("/sectionlock", PageState.DRAFT);
    PageTab t = tabs.save(Fixtures.tab(p.getId(), "main")).block();
    PageSection saved = saveSection(t, Placement.TOP, 10, "s", true);
    PageSection a = sections.findById(saved.getId()).block();
    PageSection b = sections.findById(saved.getId()).block();
    a.setHeading("A");
    sections.save(a).block();
    b.setHeading("B");
    StepVerifier.create(sections.save(b)).expectError(OptimisticLockingFailureException.class).verify();
  }

  private PageSection saveSection(PageTab tab, Placement placement, int sortOrder, String heading, boolean visible) {
    PageSection s = Fixtures.section(tab.getId(), sortOrder);
    s.setPlacement(placement);
    s.setHeading(heading);
    s.setVisible(visible);
    return sections.save(s).block();
  }

  // ---- section_media ----

  @Test
  void sectionMediaLinksCanBeReplacedAndQueried() {
    Page p1 = savePage("/p1", PageState.PUBLISHED);
    Page p2 = savePage("/p2", PageState.PUBLISHED);
    PageTab t1 = tabs.save(Fixtures.tab(p1.getId(), "main")).block();
    PageTab t2 = tabs.save(Fixtures.tab(p2.getId(), "main")).block();
    PageSection s1 = saveSection(t1, Placement.TOP, 10, "s1", true);
    PageSection s1b = saveSection(t1, Placement.TOP, 20, "s1b", false);
    PageSection s2 = saveSection(t2, Placement.TOP, 10, "s2", true);
    long m1 = media.save(Fixtures.media("m1.png")).block().getId();
    long m2 = media.save(Fixtures.media("m2.png")).block().getId();
    long m3 = media.save(Fixtures.media("m3.png")).block().getId();

    sectionMedia.replace(s1.getId(), Set.of(m1, m2)).block();
    sectionMedia.replace(s1b.getId(), Set.of(m2)).block();
    sectionMedia.replace(s2.getId(), Set.of(m2, m3)).block();

    assertThat(sectionMedia.mediaIdsOfSection(s1.getId()).collectList().block()).containsExactly(m1, m2);
    assertThat(sectionMedia.mediaIdsOfPage(p1.getId()).collectList().block()).as("distinct, hidden sections included").containsExactly(m1, m2);
    assertThat(sectionMedia.pageIdsUsing(m2).collectList().block()).containsExactly(p1.getId(), p2.getId());
    assertThat(sectionMedia.pageIdsUsing(m1).collectList().block()).containsExactly(p1.getId());
    assertThat(sectionMedia.isUsed(m3).block()).isTrue();

    // Replace is "make the stored set equal to this set".
    sectionMedia.replace(s1.getId(), Set.of(m3)).block();
    assertThat(sectionMedia.mediaIdsOfSection(s1.getId()).collectList().block()).containsExactly(m3);
    assertThat(sectionMedia.isUsed(m1).block()).isFalse();
    sectionMedia.replace(s1.getId(), Set.of()).block();
    assertThat(sectionMedia.mediaIdsOfSection(s1.getId()).collectList().block()).isEmpty();
    assertThat(sectionMedia.isUsed(999_999L).block()).isFalse();
  }

  // ---- admin search ----

  private void seedForSearch() {
    for (int i = 1; i <= 25; i++) {
      Page p = Fixtures.page("/news/item-%02d".formatted(i));
      p.setTitle("News item %02d".formatted(i));
      p.setSite(i % 2 == 0 ? Site.BIOPHOTON : Site.MAIN);
      p.setState(i <= 10 ? PageState.PUBLISHED : PageState.DRAFT);
      p.setUpdatedAt(T0.plusMinutes(i));
      pages.save(p).block();
    }
    Page g = Fixtures.page("/group");
    g.setKind(PageKind.GROUP);
    g.setTitle("Group 100% done_ok");
    g.setUpdatedAt(T0.plusMinutes(100));
    pages.save(g).block();
    Page other = Fixtures.page("/other");
    other.setTitle("Group 100X done_ok");
    other.setUpdatedAt(T0.plusMinutes(101));
    pages.save(other).block();
  }

  @Test
  void adminSearchPagesAndCountsTheTotal() {
    seedForSearch();
    var first = search.search(PageSearch.all(), PageParams.of(0, 10)).block();
    assertThat(first.totalElements()).isEqualTo(27);
    assertThat(first.items()).hasSize(10);
    assertThat(first.items().get(0).getPath()).as("newest first").isEqualTo("/other");

    var last = search.search(PageSearch.all(), PageParams.of(2, 10)).block();
    assertThat(last.items()).hasSize(7);
    assertThat(last.page()).isEqualTo(2);
    assertThat(last.size()).isEqualTo(10);
  }

  @Test
  void adminSearchFilters() {
    seedForSearch();
    PageParams all = PageParams.of(0, 100);

    var published = search.search(new PageSearch(null, PageState.PUBLISHED, null, null, PageSearch.Sort.PATH, false), all).block();
    assertThat(published.totalElements()).isEqualTo(10);
    assertThat(published.items().get(0).getPath()).isEqualTo("/news/item-01");

    var biophoton = search.search(new PageSearch(Site.BIOPHOTON, null, null, null, PageSearch.Sort.PATH, false), all).block();
    assertThat(biophoton.items()).allMatch(p -> p.getSite() == Site.BIOPHOTON);
    assertThat(biophoton.totalElements()).isEqualTo(12);

    var groups = search.search(new PageSearch(null, null, PageKind.GROUP, null, PageSearch.Sort.PATH, false), all).block();
    assertThat(groups.items()).extracting(Page::getPath).containsExactly("/group");

    var combined = search.search(new PageSearch(Site.MAIN, PageState.DRAFT, PageKind.CONTENT, "item 2", PageSearch.Sort.TITLE, true), all).block();
    assertThat(combined.items()).extracting(Page::getTitle).containsExactly("News item 25", "News item 23", "News item 21");
  }

  @Test
  void titleSearchTreatsPercentAndUnderscoreAsPlainCharacters() {
    seedForSearch();
    PageParams all = PageParams.of(0, 100);
    var literal = search.search(new PageSearch(null, null, null, "100% done_ok", PageSearch.Sort.PATH, false), all).block();
    assertThat(literal.items()).extracting(Page::getPath).containsExactly("/group");
    var percentOnly = search.search(new PageSearch(null, null, null, "%", PageSearch.Sort.PATH, false), all).block();
    assertThat(percentOnly.items()).extracting(Page::getPath).containsExactly("/group");
  }

  @Test
  void adminSearchSortsByTheChosenFieldAndKeepsPagesStable() {
    seedForSearch();
    var byPathDesc = search.search(new PageSearch(null, null, null, "News", PageSearch.Sort.PATH, true), PageParams.of(0, 5)).block();
    assertThat(byPathDesc.items()).extracting(Page::getPath)
        .containsExactly("/news/item-25", "/news/item-24", "/news/item-23", "/news/item-22", "/news/item-21");
    var next = search.search(new PageSearch(null, null, null, "News", PageSearch.Sort.PATH, true), PageParams.of(1, 5)).block();
    assertThat(next.items().get(0).getPath()).isEqualTo("/news/item-20");
  }

  @Test
  void pageParamsRejectBadValues() {
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> PageParams.of(-1, 20)).isInstanceOf(InvalidRequestException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> PageParams.of(0, 101)).isInstanceOf(InvalidRequestException.class);
  }
}
