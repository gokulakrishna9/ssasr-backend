package com.ssasr.cms.page;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.error.ConflictException;
import com.ssasr.cms.common.error.NotFoundException;
import com.ssasr.cms.common.error.Versions;
import com.ssasr.cms.common.time.Times;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Tabs of a CONTENT page (Requirement 6). Every change touches {@code page.updated_at}, because tabs change the public output. */
@Service
public class TabService {
  public static final int MAX_TABS = 10;

  private final PageRepository pages;
  private final PageTabRepository tabs;
  private final AuditService audit;
  private final TransactionalOperator tx;
  private final Clock clock;

  public TabService(PageRepository pages, PageTabRepository tabs, AuditService audit, TransactionalOperator tx, Clock clock) {
    this.pages = pages;
    this.tabs = tabs;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
  }

  public Mono<TabView> create(long pageId, CreateTabRequest request, long actorId) {
    return pages.findById(pageId).switchIfEmpty(Mono.error(new NotFoundException("Page not found.")))
        .flatMap(page -> {
          if (page.getKind() != PageKind.CONTENT) {
            return Mono.<TabView>error(new ConflictException("Only a content page has tabs."));
          }
          return tabs.countByPageId(pageId).flatMap(count -> {
            if (count >= MAX_TABS) {
              return Mono.<TabView>error(new ConflictException("A page can have at most " + MAX_TABS + " tabs."));
            }
            return slugFor(pageId, request).flatMap(slug -> tabs.maxSortOrder(pageId).flatMap(max -> {
              LocalDateTime now = Times.now(clock);
              PageTab tab = new PageTab();
              tab.setPageId(pageId);
              tab.setSlug(slug);
              tab.setTitle(request.title().strip());
              tab.setSortOrder(max + Ordering.STEP);
              tab.setVisible(request.visible() == null || request.visible());
              tab.setHasCodeContent(Boolean.TRUE.equals(request.hasCodeContent()));
              tab.setCreatedAt(now);
              tab.setUpdatedAt(now);
              tab.setUpdatedBy(actorId);
              return tx.transactional(Mono.defer(() -> tabs.save(tab).flatMap(saved -> pages.touch(pageId, now).thenReturn(saved))))
                  .flatMap(saved -> audit.record(actorId, AuditActions.CREATE, AuditActions.TAB, saved.getId(),
                      "page %d slug %s".formatted(pageId, saved.getSlug())).thenReturn(TabView.of(saved)));
            }));
          });
        });
  }

  public Mono<TabView> update(long id, UpdateTabRequest request, long actorId) {
    return find(id).flatMap(tab -> {
      Versions.require(tab.getVersion(), request.version());
      String slug = request.slug();
      return requireSlugFree(tab.getPageId(), slug, id).then(Mono.defer(() -> {
        List<String> changed = new ArrayList<>();
        change(changed, "title", tab.getTitle(), request.title().strip(), tab::setTitle);
        change(changed, "slug", tab.getSlug(), slug, tab::setSlug);
        change(changed, "visible", tab.isVisible(), request.visible(), tab::setVisible);
        change(changed, "hasCodeContent", tab.isHasCodeContent(), request.hasCodeContent(), tab::setHasCodeContent);
        if (request.pageTitle() != null) {
          String pageTitle = request.pageTitle().strip();
          change(changed, "pageTitle", tab.getPageTitle(), pageTitle.isEmpty() ? null : pageTitle, tab::setPageTitle);
        }
        if (changed.isEmpty()) {
          return Mono.just(TabView.of(tab));
        }
        LocalDateTime now = Times.now(clock);
        tab.setUpdatedAt(now);
        tab.setUpdatedBy(actorId);
        return tx.transactional(Mono.defer(() -> tabs.save(tab).flatMap(saved -> pages.touch(saved.getPageId(), now).thenReturn(saved))))
            .flatMap(saved -> audit.record(actorId, AuditActions.UPDATE, AuditActions.TAB, saved.getId(),
                "changed " + String.join(", ", changed)).thenReturn(TabView.of(saved)));
      }));
    });
  }

  /**
   * Switches the built-in layout of a tab made from a sub-page (layout spec, Requirement 17.10). ADMIN only (the
   * controller); refused for the tabs made from the pages whose text sits between code-driven parts (Requirement 14.5).
   */
  public Mono<TabView> setBuiltInLayout(long id, BuiltInLayoutRequest request, long actorId) {
    return find(id).flatMap(tab -> {
      Versions.require(tab.getVersion(), request.version());
      if (!request.enabled() && tab.getLegacyPath() != null && BuiltInLayout.isInterleaved(tab.getLegacyPath())) {
        return Mono.<TabView>error(new ConflictException("This tab mixes text and code-driven parts and keeps its built-in layout."));
      }
      if (tab.isBuiltInLayout() == request.enabled()) {
        return Mono.just(TabView.of(tab));
      }
      LocalDateTime now = Times.now(clock);
      tab.setBuiltInLayout(request.enabled());
      tab.setUpdatedAt(now);
      tab.setUpdatedBy(actorId);
      return tx.transactional(Mono.defer(() -> tabs.save(tab).flatMap(saved -> pages.touch(saved.getPageId(), now).thenReturn(saved))))
          .flatMap(saved -> audit.record(actorId, AuditActions.UPDATE, AuditActions.TAB, saved.getId(),
              "built-in layout " + (request.enabled() ? "on" : "off")).thenReturn(TabView.of(saved)));
    });
  }
  /** Renumbers the tabs of a page 10, 20, 30, ... in the given order. Returns them in the new order. */
  public Mono<List<TabView>> reorder(long pageId, OrderRequest request, long actorId) {
    return pages.findById(pageId).switchIfEmpty(Mono.error(new NotFoundException("Page not found.")))
        .then(tabs.findByPageIdOrderBySortOrderAscIdAsc(pageId).map(PageTab::getId).collectList())
        .flatMap(current -> {
          Ordering.requireSameIds(request.ids(), current, "tabs");
          List<Long> ids = request.ids();
          return tx.transactional(Mono.defer(() -> Flux.range(0, ids.size())
                  .concatMap(i -> tabs.setSortOrder(ids.get(i), Ordering.position(i)))
                  .then(pages.touch(pageId, Times.now(clock)))))
              .then(audit.record(actorId, AuditActions.UPDATE, AuditActions.PAGE, pageId, "tab order"))
              .then(tabs.findByPageIdOrderBySortOrderAscIdAsc(pageId).map(TabView::of).collectList());
        });
  }

  /** ADMIN only (the controller checks). A page keeps at least one tab. Sections of the tab go with it. */
  public Mono<Void> delete(long id, long actorId) {
    return find(id).flatMap(tab -> tabs.countByPageId(tab.getPageId()).flatMap(count -> {
      if (count <= 1) {
        return Mono.<Void>error(new ConflictException("A page must keep at least one tab."));
      }
      return tx.transactional(Mono.defer(() -> tabs.delete(tab).then(pages.touch(tab.getPageId(), Times.now(clock)))))
          .then(audit.record(actorId, AuditActions.DELETE, AuditActions.TAB, id, "page %d slug %s".formatted(tab.getPageId(), tab.getSlug())));
    }));
  }

  // ---- helpers ----

  private Mono<String> slugFor(long pageId, CreateTabRequest request) {
    if (request.slug() != null) {
      return requireSlugFree(pageId, request.slug(), null).thenReturn(request.slug());
    }
    return freeSlug(pageId, PagePaths.slugify(request.title()), 1);
  }

  private Mono<String> freeSlug(long pageId, String base, int attempt) {
    String candidate = attempt == 1 ? base : numbered(base, attempt);
    return tabs.existsByPageIdAndSlug(pageId, candidate)
        .flatMap(exists -> exists ? freeSlug(pageId, base, attempt + 1) : Mono.just(candidate));
  }

  private static String numbered(String base, int number) {
    String suffix = "-" + number;
    String stem = base.length() + suffix.length() > PagePaths.MAX_SLUG ? base.substring(0, PagePaths.MAX_SLUG - suffix.length()) : base;
    return stem.replaceAll("-+$", "") + suffix;
  }

  private Mono<Void> requireSlugFree(long pageId, String slug, Long selfId) {
    return tabs.findByPageIdAndSlug(pageId, slug).filter(other -> !Objects.equals(other.getId(), selfId))
        .flatMap(other -> Mono.<Void>error(new ConflictException("A tab with this slug already exists on this page.")))
        .then();
  }

  private Mono<PageTab> find(long id) {
    return tabs.findById(id).switchIfEmpty(Mono.error(new NotFoundException("Tab not found.")));
  }

  private static <T> void change(List<String> changed, String field, T before, T after, Consumer<T> setter) {
    if (!Objects.equals(before, after)) {
      setter.accept(after);
      changed.add(field);
    }
  }
}
