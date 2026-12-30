package com.ssasr.cms.page;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.error.ConflictException;
import com.ssasr.cms.common.error.NotFoundException;
import com.ssasr.cms.common.error.Versions;
import com.ssasr.cms.common.time.Times;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.component.ComponentService;
import com.ssasr.cms.richtext.RichTextService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Sections of a tab (Requirement 6, 7; components: layout spec, Requirement 11). Each write is one transaction: the section row, its
 * {@code section_media} rows and {@code page.updated_at}. The body or component configuration is validated first and
 * the stored text is the re-serialised validated tree, never the request text. The audit row is written after the commit, and never holds the body.
 */
@Service
public class SectionService {
  public static final int MAX_SECTIONS = 50;

  private final PageRepository pages;
  private final PageTabRepository tabs;
  private final PageSectionRepository sections;
  private final SectionMediaRepository usage;
  private final RichTextService richText;
  private final ComponentService components;
  private final SectionClaims sectionClaims;
  private final AuditService audit;
  private final TransactionalOperator tx;
  private final Clock clock;

  public SectionService(PageRepository pages, PageTabRepository tabs, PageSectionRepository sections,
      SectionMediaRepository usage, RichTextService richText, ComponentService components, SectionClaims sectionClaims, AuditService audit,
      TransactionalOperator tx, Clock clock) {
    this.pages = pages;
    this.tabs = tabs;
    this.sections = sections;
    this.usage = usage;
    this.richText = richText;
    this.components = components;
    this.sectionClaims = sectionClaims;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
  }

  public Mono<SectionChangeResponse> create(long tabId, CreateSectionRequest request, long actorId) {
    Placement placement = request.placement() == null ? Placement.TOP : request.placement();
    return findTab(tabId).flatMap(tab -> checkForCreate(request).flatMap(content ->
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
            section.setKind(content.kind());
            section.setHeading(clean(request.heading()));
            section.setBody(content.body());
            section.setComponentType(content.type());
            section.setComponentConfig(content.config());
            section.setVisible(request.visible() == null || request.visible());
            (request.layout() == null ? SectionLayout.DEFAULT : request.layout()).applyTo(section);
            section.setCreatedAt(now);
            section.setUpdatedAt(now);
            section.setUpdatedBy(actorId);
            String detail = "tab %d %s".formatted(tabId, placement) + (content.type() == null ? "" : " component " + content.type());
            return write(section, content.mediaIds(), tab.getPageId(), now)
                .flatMap(saved -> audit.record(actorId, AuditActions.CREATE, AuditActions.SECTION, saved.getId(), detail).thenReturn(saved))
                .map(this::response);
          });
        })));
  }

  public Mono<SectionChangeResponse> update(long id, UpdateSectionRequest request, long actorId) {
    return find(id).flatMap(section -> {
      Versions.require(section.getVersion(), request.version());
      return findTab(section.getTabId()).flatMap(tab -> checkForUpdate(section, request).flatMap(content -> {
        List<String> changed = new ArrayList<>();
        String heading = clean(request.heading());
        if (!Objects.equals(section.getHeading(), heading)) {
          section.setHeading(heading);
          changed.add("heading");
        }
        if (content.kind() == SectionKind.TEXT && !Objects.equals(section.getBody(), content.body())) {
          section.setBody(content.body());
          changed.add("body");
        }
        if (content.kind() == SectionKind.COMPONENT && !Objects.equals(section.getComponentConfig(), content.config())) {
          section.setComponentConfig(content.config());
          changed.add("component");
        }
        if (section.isVisible() != request.visible()) {
          section.setVisible(request.visible());
          changed.add("visible");
        }
        if (request.layout() != null && !request.layout().equals(SectionLayout.of(section))) {
          request.layout().applyTo(section);
          changed.add("layout");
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
          return Mono.just(response(section));
        }
        return move.then(Mono.defer(() -> {
          LocalDateTime now = Times.now(clock);
          section.setUpdatedAt(now);
          section.setUpdatedBy(actorId);
          return write(section, content.mediaIds(), tab.getPageId(), now);
        })).flatMap(saved -> audit.record(actorId, AuditActions.UPDATE, AuditActions.SECTION, saved.getId(),
            "changed " + String.join(", ", changed)).thenReturn(saved)).map(this::response);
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

  /** The checked content of a write: the body of a TEXT section, or the type and configuration of a COMPONENT. */
  private record Content(SectionKind kind, String body, String type, String config, Set<Long> mediaIds) {}

  private Mono<Content> checkForCreate(CreateSectionRequest request) {
    boolean hasBody = request.body() != null && !request.body().isNull();
    ComponentRequest component = request.component();
    if (hasBody == (component != null)) {
      return Mono.error(InvalidRequestException.of("body", "send either body (a text section) or component (a component section)"));
    }
    if (hasBody) {
      return text(request.body());
    }
    if (component.type() == null || component.type().isBlank()) {
      return Mono.error(InvalidRequestException.of(ComponentService.TYPE_FIELD, "is required"));
    }
    return component(component.type(), component.config());
  }

  /** The kind of a section is fixed at creation (layout spec, Requirement 11.1). */
  private Mono<Content> checkForUpdate(PageSection section, UpdateSectionRequest request) {
    boolean hasBody = request.body() != null && !request.body().isNull();
    ComponentRequest component = request.component();
    if (section.getKind() == SectionKind.TEXT) {
      if (component != null) {
        return Mono.error(InvalidRequestException.of("kind", "a text section cannot become a component section"));
      }
      if (!hasBody) {
        return Mono.error(InvalidRequestException.of("body", "is required"));
      }
      return text(request.body());
    }
    if (hasBody) {
      return Mono.error(InvalidRequestException.of("kind", "a component section cannot become a text section; send component.config"));
    }
    if (component == null) {
      return Mono.error(InvalidRequestException.of(ComponentService.CONFIG_FIELD, "is required"));
    }
    if (component.type() != null && !component.type().equals(section.getComponentType())) {
      return Mono.error(InvalidRequestException.of(ComponentService.TYPE_FIELD, "cannot change; this section is a " + section.getComponentType()));
    }
    return component(section.getComponentType(), component.config());
  }

  private Mono<Content> text(tools.jackson.databind.JsonNode body) {
    return richText.validate(body).map(v -> new Content(SectionKind.TEXT, v.json(), null, null, v.mediaIds()));
  }

  private Mono<Content> component(String type, tools.jackson.databind.JsonNode config) {
    return components.validate(type, config).map(v -> new Content(SectionKind.COMPONENT, null, type, v.json(), v.mediaIds()));
  }

  /** Section row, its media rows and the page's cache tag, in one transaction. */
  private Mono<PageSection> write(PageSection section, Set<Long> mediaIds, long pageId, LocalDateTime now) {
    return tx.transactional(Mono.defer(() -> sections.save(section)
        .flatMap(saved -> usage.replace(saved.getId(), mediaIds).then(pages.touch(pageId, now)).thenReturn(saved))));
  }

  private SectionChangeResponse response(PageSection saved) {
    return new SectionChangeResponse(SectionView.of(saved), sectionClaims.scan(saved));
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
