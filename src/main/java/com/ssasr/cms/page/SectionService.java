package com.ssasr.cms.page;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.error.ConflictException;
import com.ssasr.cms.common.error.NotFoundException;
import com.ssasr.cms.common.error.Versions;
import com.ssasr.cms.common.time.Times;
import com.ssasr.cms.richtext.ClaimScanner;
import com.ssasr.cms.richtext.RichTextService;
import com.ssasr.cms.richtext.RichTextValidator;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Sections of a tab (Requirement 6, 7). Each write is one transaction: the section row, its
 * {@code section_media} rows and {@code page.updated_at}. The body is validated first and the stored text is the
 * re-serialised validated tree, never the request text. The audit row is written after the commit, and never holds the body.
 */
@Service
public class SectionService {
  public static final int MAX_SECTIONS = 50;

  private final PageRepository pages;
  private final PageTabRepository tabs;
  private final PageSectionRepository sections;
  private final SectionMediaRepository usage;
  private final RichTextService richText;
  private final ClaimScanner claims;
  private final AuditService audit;
  private final TransactionalOperator tx;
  private final Clock clock;

  public SectionService(PageRepository pages, PageTabRepository tabs, PageSectionRepository sections,
      SectionMediaRepository usage, RichTextService richText, ClaimScanner claims, AuditService audit,
      TransactionalOperator tx, Clock clock) {
    this.pages = pages;
    this.tabs = tabs;
    this.sections = sections;
    this.usage = usage;
    this.richText = richText;
    this.claims = claims;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
  }

  public Mono<SectionChangeResponse> create(long tabId, CreateSectionRequest request, long actorId) {
    Placement placement = request.placement() == null ? Placement.TOP : request.placement();
    return findTab(tabId).flatMap(tab -> richText.validate(request.body()).flatMap(valid ->
        sections.countByTabId(tabId).flatMap(count -> {
          if (count >= MAX_SECTIONS) {
            return Mono.<SectionChangeResponse>error(new ConflictException("A tab can have at most " + MAX_SECTIONS + " sections."));
          }
          return sections.maxSortOrder(tabId, placement.name()).flatMap(max -> {
            LocalDateTime now = Times.now(clock);
            PageSection section = new PageSection();
            section.setTabId(tabId);
            section.setPlacement(placement);
            section.setSortOrder(max + Ordering.STEP);
            section.setHeading(clean(request.heading()));
            section.setBody(valid.json());
            section.setVisible(request.visible() == null || request.visible());
            section.setCreatedAt(now);
            section.setUpdatedAt(now);
            section.setUpdatedBy(actorId);
            return write(section, valid, tab.getPageId(), now)
                .flatMap(saved -> audit.record(actorId, AuditActions.CREATE, AuditActions.SECTION, saved.getId(),
                    "tab %d %s".formatted(tabId, placement)).thenReturn(saved))
                .map(saved -> response(saved, valid));
          });
        })));
  }

  public Mono<SectionChangeResponse> update(long id, UpdateSectionRequest request, long actorId) {
    return find(id).flatMap(section -> {
      Versions.require(section.getVersion(), request.version());
      return findTab(section.getTabId()).flatMap(tab -> richText.validate(request.body()).flatMap(valid -> {
        List<String> changed = new ArrayList<>();
        String heading = clean(request.heading());
        if (!Objects.equals(section.getHeading(), heading)) {
          section.setHeading(heading);
          changed.add("heading");
        }
        if (!Objects.equals(section.getBody(), valid.json())) {
          section.setBody(valid.json());
          changed.add("body");
        }
        if (section.isVisible() != request.visible()) {
          section.setVisible(request.visible());
          changed.add("visible");
        }
        Mono<Void> move = Mono.empty();
        if (request.placement() != null && request.placement() != section.getPlacement()) {
          Placement target = request.placement();
          changed.add("placement");
          move = sections.maxSortOrder(section.getTabId(), target.name()).doOnNext(max -> {
            section.setPlacement(target);
            section.setSortOrder(max + Ordering.STEP);
          }).then();
        }
        if (changed.isEmpty()) {
          return Mono.just(response(section, valid));
        }
        return move.then(Mono.defer(() -> {
          LocalDateTime now = Times.now(clock);
          section.setUpdatedAt(now);
          section.setUpdatedBy(actorId);
          return write(section, valid, tab.getPageId(), now);
        })).flatMap(saved -> audit.record(actorId, AuditActions.UPDATE, AuditActions.SECTION, saved.getId(),
            "changed " + String.join(", ", changed)).thenReturn(saved)).map(saved -> response(saved, valid));
      }));
    });
  }

  /** Renumbers the sections of one placement of a tab 10, 20, 30, ... Returns them in the new order. */
  public Mono<List<SectionView>> reorder(long tabId, SectionOrderRequest request, long actorId) {
    return findTab(tabId)
        .flatMap(tab -> sections.findByTabIdAndPlacementOrderBySortOrderAscIdAsc(tabId, request.placement())
            .map(PageSection::getId).collectList()
            .flatMap(current -> {
              Ordering.requireSameIds(request.ids(), current, "sections");
              List<Long> ids = request.ids();
              return tx.transactional(Mono.defer(() -> Flux.range(0, ids.size())
                      .concatMap(i -> sections.setSortOrder(ids.get(i), Ordering.position(i)))
                      .then(pages.touch(tab.getPageId(), Times.now(clock)))))
                  .then(audit.record(actorId, AuditActions.UPDATE, AuditActions.TAB, tabId, request.placement() + " section order"))
                  .then(sections.findByTabIdAndPlacementOrderBySortOrderAscIdAsc(tabId, request.placement())
                      .map(SectionView::of).collectList());
            }));
  }

  /** ADMIN only (the controller checks). */
  public Mono<Void> delete(long id, long actorId) {
    return find(id).flatMap(section -> findTab(section.getTabId()).flatMap(tab ->
        tx.transactional(Mono.defer(() -> sections.delete(section).then(pages.touch(tab.getPageId(), Times.now(clock)))))
            .then(audit.record(actorId, AuditActions.DELETE, AuditActions.SECTION, id, "tab " + tab.getId()))));
  }

  // ---- helpers ----

  /** Section row, its media rows and the page's cache tag, in one transaction. */
  private Mono<PageSection> write(PageSection section, RichTextValidator.Valid valid, long pageId, LocalDateTime now) {
    return tx.transactional(Mono.defer(() -> sections.save(section)
        .flatMap(saved -> usage.replace(saved.getId(), valid.mediaIds()).then(pages.touch(pageId, now)).thenReturn(saved))));
  }

  private SectionChangeResponse response(PageSection saved, RichTextValidator.Valid valid) {
    return new SectionChangeResponse(SectionView.of(saved), claims.scanSection(saved.getId(), saved.getHeading(), valid.body()));
  }

  private Mono<PageSection> find(long id) {
    return sections.findById(id).switchIfEmpty(Mono.error(new NotFoundException("Section not found.")));
  }

  private Mono<PageTab> findTab(long id) {
    return tabs.findById(id).switchIfEmpty(Mono.error(new NotFoundException("Tab not found.")));
  }

  private static String clean(String text) {
    if (text == null) {
      return null;
    }
    String trimmed = text.strip();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
