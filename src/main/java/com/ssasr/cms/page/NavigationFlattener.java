package com.ssasr.cms.page;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.time.Times;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Turns the third menu level into tabs (layout spec, Requirement 17.5 to 17.7, design "Navigation depth"). Runs at
 * every start-up after the seed ({@link com.ssasr.cms.seed.SeedRunner} is order 2) and converts each page that has a
 * grandparent: its tabs become tabs of its parent, its sections move with them (so Editors' text, layout and versions
 * are kept), and the page is deleted. A parent that was a menu group becomes a content page. A second run finds no
 * page with a grandparent and changes nothing. Each sub-page is converted in its own transaction.
 */
@Component
@Order(3)
public class NavigationFlattener implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(NavigationFlattener.class);
  static final int MAX_TAB_TITLE = 100;
  static final int MAX_SLUG = 60;

  /** What a run did: sub-pages turned into tabs, parents that received them, and pages left alone with the reason. */
  public record Result(int converted, int parents, List<String> skipped) {}

  private final PageRepository pages;
  private final PageTabRepository tabs;
  private final PageSectionRepository sections;
  private final AuditService audit;
  private final TransactionalOperator tx;
  private final NavigationService navigation;
  private final Clock clock;

  public NavigationFlattener(PageRepository pages, PageTabRepository tabs, PageSectionRepository sections, AuditService audit,
      TransactionalOperator tx, NavigationService navigation, Clock clock) {
    this.pages = pages;
    this.tabs = tabs;
    this.sections = sections;
    this.audit = audit;
    this.tx = tx;
    this.navigation = navigation;
    this.clock = clock;
  }

  @Override
  public void run(ApplicationArguments args) {
    Result result = flatten().block();
    if (result != null && (result.converted() > 0 || !result.skipped().isEmpty())) {
      LOG.info("Sub-pages turned into tabs: {} sub-pages into {} pages; left alone: {}", result.converted(), result.parents(),
          result.skipped().isEmpty() ? "none" : String.join("; ", result.skipped()));
    }
  }

  public Mono<Result> flatten() {
    return pages.findAll().collectList().flatMap(all -> {
      Map<Long, Page> byId = all.stream().collect(Collectors.toMap(Page::getId, Function.identity()));
      Set<Long> hasChildren = all.stream().map(Page::getParentId).filter(id -> id != null).collect(Collectors.toSet());
      List<Page> deep = all.stream()
          .filter(p -> p.getParentId() != null && byId.containsKey(p.getParentId()) && byId.get(p.getParentId()).getParentId() != null)
          .sorted(Comparator.comparing(Page::getParentId).thenComparingInt(Page::getSortOrder).thenComparing(Page::getId))
          .toList();
      List<String> skipped = new java.util.ArrayList<>();
      List<Page> convertible = deep.stream().filter(p -> {
        if (p.getKind() != PageKind.CONTENT) {
          skipped.add(p.getPath() + " (a " + p.getKind() + " cannot become a tab)");
          return false;
        }
        if (hasChildren.contains(p.getId())) {
          skipped.add(p.getPath() + " (it has sub-pages of its own)");
          return false;
        }
        return true;
      }).toList();
      if (convertible.isEmpty()) {
        return Mono.just(new Result(0, 0, skipped));
      }
      Set<Long> parents = new LinkedHashSet<>();
      convertible.forEach(p -> parents.add(p.getParentId()));
      LocalDateTime now = Times.now(clock);
      return Flux.fromIterable(convertible)
          .concatMap(sub -> tx.transactional(convert(sub, now)))
          .thenMany(Flux.fromIterable(parents).concatMap(id -> tx.transactional(finishParent(id, byId.get(id).getKind(), now))))
          .then(Mono.fromRunnable(navigation::invalidate))
          .thenReturn(new Result(convertible.size(), parents.size(), skipped));
    });
  }

  /** One sub-page: its tabs become tabs of its parent, its sections move along, then the page is deleted. */
  private Mono<Void> convert(Page sub, LocalDateTime now) {
    long parentId = sub.getParentId();
    String segment = sub.getPath().substring(sub.getPath().lastIndexOf('/') + 1);
    Mono<Set<String>> taken = tabs.findByPageIdOrderBySortOrderAscIdAsc(parentId).map(PageTab::getSlug).collect(Collectors.toCollection(HashSet::new));
    return Mono.zip(taken, tabs.maxSortOrder(parentId), tabs.findByPageIdOrderBySortOrderAscIdAsc(sub.getId()).collectList())
        .flatMap(t -> {
          Set<String> slugs = t.getT1();
          int[] position = {t.getT2()};
          List<PageTab> own = t.getT3();
          boolean single = own.size() <= 1;
          return Flux.range(0, own.size()).concatMap(i -> {
            PageTab old = own.get(i);
            String slug = unique(single ? segment : cut(segment + "-" + old.getSlug(), MAX_SLUG), slugs);
            slugs.add(slug);
            position[0] += Ordering.STEP;
            PageTab tab = new PageTab();
            tab.setPageId(parentId);
            tab.setSlug(slug);
            tab.setTitle(cut(single ? sub.getMenuLabel() : sub.getMenuLabel() + ": " + old.getTitle(), MAX_TAB_TITLE));
            tab.setSortOrder(position[0]);
            tab.setVisible(old.isVisible() && sub.getState() == PageState.PUBLISHED);
            tab.setHasCodeContent(old.isHasCodeContent());
            tab.setPageTitle(cut(sub.getTitle(), 200));
            tab.setBuiltInLayout(sub.isBuiltInLayout());
            tab.setLegacyPath(i == 0 ? sub.getPath() : null);
            tab.setCreatedAt(now);
            tab.setUpdatedAt(now);
            return tabs.save(tab).flatMap(saved -> sections.moveToTab(old.getId(), saved.getId()));
          }).then();
        })
        .then(pages.delete(sub))
        .then(audit.record(null, AuditActions.UPDATE, AuditActions.PAGE, parentId, cut("tab from " + sub.getPath(), 200)));
  }

  /** A parent that was a menu group becomes a content page that shows its tabs; empty tabs of the group go. */
  private Mono<Void> finishParent(long id, PageKind kindBefore, LocalDateTime now) {
    return pages.findById(id).flatMap(parent -> {
      Mono<Void> removeEmpty = kindBefore != PageKind.GROUP ? Mono.empty()
          : tabs.findByPageIdOrderBySortOrderAscIdAsc(id)
              .filter(tab -> tab.getLegacyPath() == null && !tab.isHasCodeContent())
              .concatMap(tab -> sections.countByTabId(tab.getId()).flatMap(n -> n == 0 ? tabs.delete(tab) : Mono.empty()))
              .then();
      if (parent.getKind() == PageKind.GROUP) {
        parent.setKind(PageKind.CONTENT);
      }
      parent.setUpdatedAt(now);
      return removeEmpty.then(pages.save(parent)).then();
    });
  }

  /** {@code base}, or {@code base-2}, {@code base-3}, ... when a tab of the page already has it. */
  static String unique(String base, Set<String> taken) {
    if (!taken.contains(base)) {
      return base;
    }
    for (int n = 2; ; n++) {
      String suffix = "-" + n;
      String candidate = cut(base, MAX_SLUG - suffix.length()) + suffix;
      if (!taken.contains(candidate)) {
        return candidate;
      }
    }
  }

  private static String cut(String text, int max) {
    return text == null || text.length() <= max ? text : text.substring(0, max).strip();
  }
}
