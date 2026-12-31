package com.ssasr.cms.page;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.error.ConflictException;
import com.ssasr.cms.common.error.FieldProblem;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.common.error.NotFoundException;
import com.ssasr.cms.common.error.Versions;
import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.common.paging.PageResponse;
import com.ssasr.cms.common.time.Times;
import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaKind;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.richtext.ClaimScanner;
import com.ssasr.cms.richtext.ClaimWarning;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/**
 * Pages: list, read, create, change, publish, unpublish, archive, restore and delete (Requirement 6).
 * Tabs and sections have their own services; they touch {@code page.updated_at} so a page's cache tag moves.
 */
@Service
public class PageService {
  private static final int MAX_AUDIT_DETAIL = 900;
  private static final String PATH_RULE = "must be / or lower-case letters, digits and hyphens, in segments separated by /";

  private final PageRepository pages;
  private final PageSearchRepository search;
  private final PageTabRepository tabs;
  private final PageSectionRepository sections;
  private final SectionMediaRepository usage;
  private final MediaRepository media;
  private final ClaimScanner claims;
  private final AuditService audit;
  private final TransactionalOperator tx;
  private final Clock clock;
  private final NavigationService navigation;
  private final SectionClaims sectionClaims;

  public PageService(PageRepository pages, PageSearchRepository search, PageTabRepository tabs,
      PageSectionRepository sections, SectionMediaRepository usage, MediaRepository media, ClaimScanner claims,
      AuditService audit, TransactionalOperator tx, Clock clock, NavigationService navigation, SectionClaims sectionClaims) {
    this.pages = pages;
    this.search = search;
    this.tabs = tabs;
    this.sections = sections;
    this.usage = usage;
    this.media = media;
    this.claims = claims;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
    this.navigation = navigation;
    this.sectionClaims = sectionClaims;
  }

  // ---- read ----

  public Mono<PageResponse<PageView>> list(PageSearch filter, PageParams params) {
    return search.search(filter, params).map(result -> result.map(PageView::of));
  }

  public Mono<PageDetailView> get(long id) {
    return find(id).flatMap(page -> Mono.zip(
            tabs.findByPageIdOrderBySortOrderAscIdAsc(id).collectList(),
            sections.findAllByPageId(id).collectList(),
            claimWarnings(page))
        .map(t -> {
          Map<Long, List<SectionView>> byTab = new LinkedHashMap<>();
          t.getT2().forEach(s -> byTab.computeIfAbsent(s.getTabId(), k -> new ArrayList<>()).add(SectionView.of(s)));
          List<TabDetailView> tabViews = t.getT1().stream()
              .map(tab -> TabDetailView.of(tab, byTab.getOrDefault(tab.getId(), List.of()))).toList();
          return new PageDetailView(PageView.of(page), tabViews, t.getT3());
        }));
  }

  // ---- create and change ----

  public Mono<PageChangeResponse> create(CreatePageRequest request, long actorId) {
    return Mono.defer(() -> {
      PageKind kind = request.kind() == null ? PageKind.CONTENT : request.kind();
      String path;
      if (kind == PageKind.LINK) {
        requireLinkTarget(request.linkTarget());
        path = "/_link/new-" + UUID.randomUUID(); // replaced by /_link/<id> once the id is known
      } else {
        path = requirePath(request.path(), request.linkTarget());
      }
      LocalDateTime now = Times.now(clock);
      Page page = new Page();
      page.setSite(request.site());
      page.setPath(path);
      page.setKind(kind);
      page.setLinkTarget(kind == PageKind.LINK ? request.linkTarget().strip() : null);
      page.setParentId(request.parentId());
      page.setTitle(request.title().strip());
      page.setMenuLabel(request.menuLabel() == null || request.menuLabel().isBlank() ? page.getTitle() : request.menuLabel().strip());
      page.setShowInMenu(request.showInMenu() == null || request.showInMenu());
      page.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
      page.setMetaDescription(clean(request.metaDescription()));
      page.setState(PageState.DRAFT);
      page.setCreatedAt(now);
      page.setUpdatedAt(now);
      page.setUpdatedBy(actorId);
      return checkParent(null, request.parentId())
          .then(checkDepth(null, request.parentId(), kind))
          .then(checkPathFree(path, null))
          .then(tx.transactional(Mono.defer(() -> insert(page, now, actorId))))
          .flatMap(saved -> audit.record(actorId, AuditActions.CREATE, AuditActions.PAGE, saved.getId(),
                  "%s %s".formatted(saved.getKind(), saved.getPath())).thenReturn(saved))
          .flatMap(this::changeResponse)
          .doOnSuccess(response -> navigation.invalidate());
    });
  }

  /** CONTENT gets its first tab, {@code main}; LINK gets its permanent placeholder path once the id is known. */
  private Mono<Page> insert(Page page, LocalDateTime now, long actorId) {
    return pages.save(page).flatMap(saved -> switch (saved.getKind()) {
      case CONTENT -> {
        PageTab main = new PageTab();
        main.setPageId(saved.getId());
        main.setSlug("main");
        main.setTitle("Main");
        main.setSortOrder(10);
        main.setVisible(true);
        main.setHasCodeContent(false);
        main.setCreatedAt(now);
        main.setUpdatedAt(now);
        main.setUpdatedBy(actorId);
        yield tabs.save(main).thenReturn(saved);
      }
      case LINK -> {
        saved.setPath(PagePaths.linkPlaceholder(saved.getId()));
        yield pages.save(saved);
      }
      case GROUP -> Mono.just(saved);
    });
  }

  public Mono<PageChangeResponse> update(long id, UpdatePageRequest request, long actorId) {
    return find(id).flatMap(page -> {
      Versions.require(page.getVersion(), request.version());
      String path = page.getKind() == PageKind.LINK ? page.getPath() : requirePath(request.path(), request.linkTarget());
      String linkTarget = page.getKind() == PageKind.LINK ? requireLinkTarget(request.linkTarget()) : null;
      Long oldParent = page.getParentId();
      List<String> changed = new ArrayList<>();
      change(changed, "site", page.getSite(), request.site(), page::setSite);
      change(changed, "path", page.getPath(), path, page::setPath);
      change(changed, "linkTarget", page.getLinkTarget(), linkTarget, page::setLinkTarget);
      change(changed, "parent", page.getParentId(), request.parentId(), page::setParentId);
      change(changed, "title", page.getTitle(), request.title().strip(), page::setTitle);
      change(changed, "menuLabel", page.getMenuLabel(), request.menuLabel().strip(), page::setMenuLabel);
      change(changed, "showInMenu", page.isShowInMenu(), request.showInMenu(), page::setShowInMenu);
      change(changed, "sortOrder", page.getSortOrder(), request.sortOrder(), page::setSortOrder);
      change(changed, "metaDescription", page.getMetaDescription(), clean(request.metaDescription()), page::setMetaDescription);
      if (request.tabStyle() != null) {
        change(changed, "tabStyle", page.getTabStyle(), request.tabStyle(), page::setTabStyle);
      }
      return checkParent(id, request.parentId())
          // Only a new parent is checked, so a page of a tree from before the depth rule can still be edited.
          .then(Objects.equals(oldParent, request.parentId()) ? Mono.<Void>empty() : checkDepth(id, request.parentId(), page.getKind()))
          .then(checkPathFree(path, id))
          .then(Mono.defer(() -> {
            if (changed.isEmpty()) {
              return Mono.just(page);
            }
            page.setUpdatedAt(Times.now(clock));
            page.setUpdatedBy(actorId);
            return pages.save(page).flatMap(saved -> audit.record(actorId, AuditActions.UPDATE, AuditActions.PAGE,
                saved.getId(), "changed " + String.join(", ", changed)).thenReturn(saved));
          }));
    }).flatMap(this::changeResponse).doOnSuccess(response -> navigation.invalidate());
  }

  // ---- built-in layout ----

  public Mono<PageChangeResponse> setBuiltInLayout(long id, BuiltInLayoutRequest request, long actorId) {
    return find(id).flatMap(page -> {
      Versions.require(page.getVersion(), request.version());
      if (!request.enabled() && BuiltInLayout.isInterleaved(page.getPath())) {
        return Mono.<Page>error(new ConflictException("This page mixes text and code-driven parts and keeps its built-in layout."));
      }
      if (page.isBuiltInLayout() == request.enabled()) {
        return Mono.just(page);
      }
      page.setBuiltInLayout(request.enabled());
      page.setUpdatedAt(Times.now(clock));
      page.setUpdatedBy(actorId);
      return pages.save(page).flatMap(saved -> audit.record(actorId, AuditActions.UPDATE, AuditActions.PAGE, saved.getId(),
          "built-in layout " + (request.enabled() ? "on" : "off")).thenReturn(saved));
    }).flatMap(this::changeResponse);
  }

  // ---- state ----

  public Mono<PageChangeResponse> transition(long id, PageStateMachine.Action action, StateChangeRequest request, long actorId) {
    boolean acknowledged = request != null && Boolean.TRUE.equals(request.acknowledgeClaims());
    return find(id).flatMap(page -> {
      if (request != null && request.version() != null) {
        Versions.require(page.getVersion(), request.version());
      }
      PageState from = page.getState();
      PageState to = PageStateMachine.apply(from, action);
      Mono<List<ClaimWarning>> gate = switch (action) {
        case PUBLISH -> publishGate(page, acknowledged);
        case ARCHIVE -> requireNoPublishedChild(page, "archived").thenReturn(List.<ClaimWarning>of());
        default -> Mono.just(List.<ClaimWarning>of());
      };
      return gate.flatMap(warnings -> {
        page.setState(to);
        page.setUpdatedAt(Times.now(clock));
        page.setUpdatedBy(actorId);
        return pages.save(page).flatMap(saved -> audit.record(actorId, auditAction(action), AuditActions.PAGE, saved.getId(),
                truncate(from + " -> " + to + claimSummary(warnings))).thenReturn(saved))
            .map(saved -> new PageChangeResponse(PageView.of(saved), warnings));
      });
    }).doOnSuccess(response -> navigation.invalidate());
  }

  private Mono<List<ClaimWarning>> publishGate(Page page, boolean acknowledged) {
    Mono<Void> alt = page.getKind() == PageKind.CONTENT ? requireAltText(page.getId()) : Mono.empty();
    return alt.then(claimWarnings(page)).flatMap(warnings -> {
      if (!warnings.isEmpty() && !acknowledged) {
        return Mono.<List<ClaimWarning>>error(InvalidRequestException.of("acknowledgeClaims",
            "The page contains claim terms (" + claimSummary(warnings).substring(" claims: ".length())
                + "). Review them, then publish again with acknowledgeClaims set to true."));
      }
      return Mono.just(warnings);
    });
  }

  /** Every image used on the page needs alt text before the page goes public (Requirement 8.3). */
  private Mono<Void> requireAltText(long pageId) {
    return usage.mediaIdsOfPage(pageId).collectList()
        .flatMap(ids -> ids.isEmpty()
            ? Mono.just(List.<Media>of())
            // an image needs alt text; a video or document needs a title (layout spec, Requirement 12.4)
            : media.findByIdIn(ids).filter(PageService::undescribed).sort(Comparator.comparing(Media::getId)).collectList())
        .flatMap(missing -> missing.isEmpty()
            ? Mono.<Void>empty()
            : Mono.<Void>error(new InvalidRequestException(missing.stream()
                .map(m -> new FieldProblem("media." + m.getId(), switch (m.getKind()) {
                  case IMAGE -> "Image " + m.getId() + " has no alt text";
                  case VIDEO -> "Video " + m.getId() + " has no title";
                  case DOCUMENT -> "Document " + m.getId() + " has no title";
                })).toList())));
  }

  private static boolean undescribed(Media m) {
    String text = m.getKind() == MediaKind.IMAGE ? m.getAltText() : m.getTitle();
    return text == null || text.isBlank();
  }

  private Mono<Void> requireNoPublishedChild(Page page, String what) {
    return pages.existsByParentIdAndState(page.getId(), PageState.PUBLISHED).flatMap(exists -> exists
        ? Mono.<Void>error(new ConflictException("This page has published child pages, so it cannot be " + what
            + ". Unpublish or move them first."))
        : Mono.<Void>empty());
  }

  // ---- delete ----

  public Mono<Void> delete(long id, long actorId) {
    return find(id).flatMap(page -> pages.findByParentIdOrderBySortOrderAscIdAsc(id).collectList().flatMap(children -> {
      if (children.stream().anyMatch(c -> c.getState() == PageState.PUBLISHED)) {
        return Mono.<Void>error(new ConflictException("This page has published child pages, so it cannot be deleted. Unpublish or move them first."));
      }
      if (!children.isEmpty()) {
        return Mono.<Void>error(new ConflictException("This page has child pages, so it cannot be deleted. Move or delete them first."));
      }
      return pages.delete(page).then(audit.record(actorId, AuditActions.DELETE, AuditActions.PAGE, id, page.getPath()))
          .doOnSuccess(done -> navigation.invalidate());
    }));
  }

  // ---- shared ----

  /** The terms visitors would meet: the title and, for CONTENT, every visible section of every visible tab. */
  Mono<List<ClaimWarning>> claimWarnings(Page page) {
    Mono<List<PageSection>> visible = page.getKind() == PageKind.CONTENT
        ? sections.findVisibleByPageId(page.getId()).collectList()
        : Mono.just(List.<PageSection>of());
    return visible.map(list -> {
      List<ClaimWarning> found = new ArrayList<>(claims.scanTitle(page.getTitle()));
      for (PageSection s : list) {
        found.addAll(sectionClaims.scan(s));
      }
      return found;
    });
  }

  private Mono<PageChangeResponse> changeResponse(Page page) {
    return claimWarnings(page).map(warnings -> new PageChangeResponse(PageView.of(page), warnings));
  }

  private Mono<Page> find(long id) {
    return pages.findById(id).switchIfEmpty(Mono.error(new NotFoundException("Page not found.")));
  }

  /** The path must be free; the page being changed may keep its own. A parallel duplicate is stopped by the unique key (409). */
  private Mono<Void> checkPathFree(String path, Long selfId) {
    return pages.findByPath(path).filter(other -> !Objects.equals(other.getId(), selfId))
        .flatMap(other -> Mono.<Void>error(new ConflictException("A page with this path already exists.")))
        .then();
  }

  /**
   * The menu has two levels (layout spec, Requirement 17.2): a page may only be placed below a top-level page, a page
   * that has sub-pages may not be placed below any page, and a menu group stays at the top level.
   */
  private Mono<Void> checkDepth(Long pageId, Long parentId, PageKind kind) {
    if (parentId == null) {
      return Mono.empty();
    }
    Mono<Boolean> hasChildren = pageId == null ? Mono.just(false) : pages.existsByParentId(pageId);
    return pages.findById(parentId).zipWith(hasChildren).flatMap(t -> DepthRule
        .refusal(kind, t.getT1().getTitle(), t.getT1().getParentId() == null, t.getT2())
        .map(reason -> Mono.<Void>error(InvalidRequestException.of("parentId", reason)))
        .orElse(Mono.empty()));
  }
  /** A parent exists, is not a LINK, and is not the page itself or one of its descendants. */
  private Mono<Void> checkParent(Long pageId, Long parentId) {
    return parentId == null ? Mono.empty() : walkUp(pageId, parentId, 0);
  }

  private Mono<Void> walkUp(Long pageId, Long currentId, int depth) {
    if (Objects.equals(pageId, currentId)) {
      return Mono.error(InvalidRequestException.of("parentId", "a page cannot be placed below itself"));
    }
    if (depth > 50) {
      return Mono.error(InvalidRequestException.of("parentId", "the page tree is too deep"));
    }
    return pages.findById(currentId)
        .switchIfEmpty(depth == 0 ? Mono.<Page>error(InvalidRequestException.of("parentId", "the parent page does not exist")) : Mono.<Page>empty())
        .flatMap(current -> {
          if (depth == 0 && current.getKind() == PageKind.LINK) {
            return Mono.<Void>error(InvalidRequestException.of("parentId", "a link cannot have child pages"));
          }
          return current.getParentId() == null ? Mono.<Void>empty() : walkUp(pageId, current.getParentId(), depth + 1);
        });
  }

  private static String requirePath(String path, String linkTarget) {
    if (linkTarget != null && !linkTarget.isBlank()) {
      throw InvalidRequestException.of("linkTarget", "only a link has a link target");
    }
    if (!PagePaths.isValidPath(path)) {
      throw InvalidRequestException.of("path", PATH_RULE + ", at most " + PagePaths.MAX_PATH + " characters");
    }
    return path;
  }

  private static String requireLinkTarget(String linkTarget) {
    if (linkTarget == null || !PagePaths.isValidLinkTarget(linkTarget.strip())) {
      throw InvalidRequestException.of("linkTarget", "must be a page path or an http(s) address");
    }
    return linkTarget.strip();
  }

  private static <T> void change(List<String> changed, String field, T before, T after, Consumer<T> setter) {
    if (!Objects.equals(before, after)) {
      setter.accept(after);
      changed.add(field);
    }
  }

  private static String clean(String text) {
    if (text == null) {
      return null;
    }
    String trimmed = text.strip();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static String auditAction(PageStateMachine.Action action) {
    return switch (action) {
      case PUBLISH -> AuditActions.PUBLISH;
      case UNPUBLISH -> AuditActions.UNPUBLISH;
      case ARCHIVE -> AuditActions.ARCHIVE;
      case RESTORE -> AuditActions.RESTORE;
    };
  }

  /** {@code " claims: term (field), ..."} or an empty string. */
  static String claimSummary(List<ClaimWarning> warnings) {
    if (warnings.isEmpty()) {
      return "";
    }
    return " claims: " + String.join(", ", warnings.stream()
        .map(w -> w.term() + " (" + w.field() + (w.sectionId() == null ? "" : " of section " + w.sectionId()) + ")").toList());
  }

  private static String truncate(String text) {
    return text.length() <= MAX_AUDIT_DETAIL ? text : text.substring(0, MAX_AUDIT_DETAIL);
  }
}
