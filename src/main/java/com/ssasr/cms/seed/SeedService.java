package com.ssasr.cms.seed;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.time.Times;
import com.ssasr.cms.media.ImageSniffer;
import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.media.MediaStorage;
import com.ssasr.cms.page.NavigationService;
import com.ssasr.cms.page.BuiltInLayout;
import com.ssasr.cms.page.Page;
import com.ssasr.cms.page.PageKind;
import com.ssasr.cms.page.PagePaths;
import com.ssasr.cms.page.PageRepository;
import com.ssasr.cms.page.PageSection;
import com.ssasr.cms.page.PageSectionRepository;
import com.ssasr.cms.page.PageState;
import com.ssasr.cms.page.PageTab;
import com.ssasr.cms.page.PageTabRepository;
import com.ssasr.cms.page.Placement;
import com.ssasr.cms.page.SectionMediaRepository;
import com.ssasr.cms.page.Site;
import com.ssasr.cms.richtext.RichTextService;
import com.ssasr.cms.richtext.RichTextValidator;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Loads today's website text into an empty database (Requirement 3). Safe to run again and again: a page or image
 * that already exists is left exactly as it is, so a change made by an Editor is never overwritten. Everything the
 * seed creates is PUBLISHED, so the site shows the same text as before.
 *
 * <p>A page is found by its path, an image by its file name, and a LINK (which has no path of its own) by its parent
 * and menu label. Every body is checked by the same rich-text rules as an Editor's save; one that fails stops the run
 * with the page and the failing path in the message. Each page is created in one transaction, so a failure leaves no
 * half page, and the next run continues with the pages that are missing.
 */
@Service
public class SeedService {
  private static final Logger LOG = LoggerFactory.getLogger(SeedService.class);

  /** What a run did. */
  public record Result(int pagesCreated, int pagesSkipped, int mediaCreated, int mediaSkipped) {}

  private final PageRepository pages;
  private final PageTabRepository tabs;
  private final PageSectionRepository sections;
  private final SectionMediaRepository usage;
  private final MediaRepository media;
  private final MediaStorage storage;
  private final RichTextService richText;
  private final AuditService audit;
  private final NavigationService navigation;
  private final TransactionalOperator tx;
  private final Clock clock;

  public SeedService(PageRepository pages, PageTabRepository tabs, PageSectionRepository sections,
      SectionMediaRepository usage, MediaRepository media, MediaStorage storage, RichTextService richText,
      AuditService audit, NavigationService navigation, TransactionalOperator tx, Clock clock) {
    this.pages = pages;
    this.tabs = tabs;
    this.sections = sections;
    this.usage = usage;
    this.media = media;
    this.storage = storage;
    this.richText = richText;
    this.audit = audit;
    this.navigation = navigation;
    this.tx = tx;
    this.clock = clock;
  }

  public Mono<Result> run() {
    return Mono.defer(() -> run(SeedModel.load()));
  }

  /** Runs the given seed. Public for tests that use a small seed. */
  public Mono<Result> run(SeedModel model) {
    Map<String, Long> mediaIds = new HashMap<>();
    Map<String, Long> pageIds = new HashMap<>();
    AtomicInteger mediaCreated = new AtomicInteger();
    AtomicInteger mediaSkipped = new AtomicInteger();
    AtomicInteger pagesCreated = new AtomicInteger();
    AtomicInteger pagesSkipped = new AtomicInteger();
    return Flux.fromIterable(model.media())
        .concatMap(m -> seedMedia(m, mediaIds, mediaCreated, mediaSkipped))
        .thenMany(Flux.fromIterable(model.pages()).concatMap(p -> seedPage(p, pageIds, mediaIds, pagesCreated, pagesSkipped)))
        .then(Mono.fromSupplier(() -> new Result(pagesCreated.get(), pagesSkipped.get(), mediaCreated.get(), mediaSkipped.get())))
        .doOnNext(result -> {
          navigation.invalidate();
          LOG.info("Seed finished: pages created {}, skipped {}; images created {}, skipped {}",
              result.pagesCreated(), result.pagesSkipped(), result.mediaCreated(), result.mediaSkipped());
        });
  }

  // ---- media ----

  private Mono<Void> seedMedia(SeedModel.SeedMedia seed, Map<String, Long> ids, AtomicInteger created, AtomicInteger skipped) {
    return media.findByFileName(seed.fileName())
        .doOnNext(existing -> {
          ids.put(seed.fileName(), existing.getId());
          skipped.incrementAndGet();
        })
        .hasElement()
        .flatMap(found -> found ? Mono.<Void>empty() : createMedia(seed, ids, created));
  }

  private Mono<Void> createMedia(SeedModel.SeedMedia seed, Map<String, Long> ids, AtomicInteger created) {
    byte[] bytes = SeedModel.mediaFile(seed.fileName());
    ImageSniffer.Result sniffed;
    try {
      sniffed = ImageSniffer.sniff(bytes);
    } catch (ImageSniffer.InvalidImageException e) {
      return Mono.error(new IllegalStateException("Seed image " + seed.fileName() + " (" + seed.originalName() + ") is not usable: " + e.getMessage()));
    }
    Media row = new Media();
    row.setFileName(seed.fileName());
    row.setOriginalName(seed.originalName());
    row.setContentType(sniffed.contentType());
    row.setSizeBytes(bytes.length);
    row.setWidth(sniffed.width());
    row.setHeight(sniffed.height());
    row.setAltText(seed.altText());
    row.setCaption(seed.caption());
    row.setCredit(seed.credit());
    row.setCopyrightCleared(seed.copyrightCleared());
    row.setCopyrightNote(seed.copyrightNote());
    row.setCreatedAt(Times.now(clock));
    // a file left behind by an earlier, interrupted run is reused
    return storage.open(seed.fileName())
        .hasElement()
        .flatMap(present -> present ? Mono.<Void>empty() : storage.save(seed.fileName(), bytes))
        .then(Mono.defer(() -> media.save(row)))
        .doOnNext(saved -> {
          ids.put(seed.fileName(), saved.getId());
          created.incrementAndGet();
        })
        .flatMap(saved -> audit.record(null, AuditActions.CREATE, AuditActions.MEDIA, saved.getId(), "seed"));
  }

  // ---- pages ----

  /** Marks a seed page that exists as a tab now (its sub-page was converted); no page id. */
  private static final Long CONVERTED = -1L;

  private Mono<Void> seedPage(SeedModel.SeedPage seed, Map<String, Long> pageIds, Map<String, Long> mediaIds,
      AtomicInteger created, AtomicInteger skipped) {
    Long parentId;
    if (seed.parentPath() == null) {
      parentId = null;
    } else {
      parentId = pageIds.get(seed.parentPath());
      if (parentId == null) {
        return Mono.error(new IllegalStateException("Seed page " + describe(seed) + " has a parent that does not exist: " + seed.parentPath()));
      }
    }
    boolean link = PageKind.valueOf(seed.kind()) == PageKind.LINK;
    String key = link ? "link:" + seed.parentPath() + ":" + seed.menuLabel() : seed.path();
    Mono<Long> existing = link
        ? pages.findByParentIdOrderBySortOrderAscIdAsc(parentId)
            .filter(p -> p.getKind() == PageKind.LINK && seed.menuLabel().equals(p.getMenuLabel()))
            .next().map(Page::getId)
        : pages.findByPath(seed.path()).map(Page::getId)
            // A sub-page that NavigationFlattener turned into a tab (layout spec, Requirement 17.7) is not created again.
            .switchIfEmpty(tabs.existsByLegacyPath(seed.path()).flatMap(converted -> converted ? Mono.just(CONVERTED) : Mono.<Long>empty()));
    return existing
        .doOnNext(id -> {
          if (CONVERTED.equals(id)) {
            skipped.incrementAndGet();
            return;
          }
          pageIds.put(key, id);
          if (!link) {
            pageIds.put(seed.path(), id);
          }
          skipped.incrementAndGet();
        })
        .hasElement()
        .flatMap(found -> found ? Mono.<Void>empty() : createPage(seed, parentId, key, pageIds, mediaIds, created));
  }

  private Mono<Void> createPage(SeedModel.SeedPage seed, Long parentId, String key, Map<String, Long> pageIds,
      Map<String, Long> mediaIds, AtomicInteger created) {
    // validate every body first, so a bad one stops the run before anything of this page is written
    List<Mono<List<Prepared>>> perTab = new ArrayList<>();
    for (SeedModel.SeedTab tab : seed.tabs()) {
      perTab.add(Flux.fromIterable(tab.sections())
          .concatMap(section -> prepare(seed, section, mediaIds))
          .collectList());
    }
    return Flux.concat(perTab).collectList().flatMap(prepared -> tx.transactional(Mono.defer(() -> write(seed, parentId, prepared))))
        .flatMap(saved -> audit.record(null, AuditActions.CREATE, AuditActions.PAGE, saved.getId(), "seed " + saved.getKind())
            .thenReturn(saved))
        .doOnNext(saved -> {
          pageIds.put(key, saved.getId());
          if (saved.getKind() != PageKind.LINK) {
            pageIds.put(saved.getPath(), saved.getId());
          }
          created.incrementAndGet();
        })
        .then();
  }

  private record Prepared(SeedModel.SeedSection seed, RichTextValidator.Valid valid) {}

  private Mono<Prepared> prepare(SeedModel.SeedPage page, SeedModel.SeedSection section, Map<String, Long> mediaIds) {
    JsonNode body = section.body().deepCopy();
    try {
      resolveMedia(body, mediaIds);
    } catch (IllegalStateException e) {
      return Mono.error(new IllegalStateException("Seed page " + describe(page) + ": " + e.getMessage()));
    }
    return richText.validate(body)
        .map(valid -> new Prepared(section, valid))
        .onErrorMap(com.ssasr.cms.common.error.InvalidRequestException.class, e -> new IllegalStateException(
            "Seed page " + describe(page) + " has a body that fails the rich-text rules: "
                + e.errors().stream().map(f -> f.field() + " " + f.message()).toList()));
  }

  private Mono<Page> write(SeedModel.SeedPage seed, Long parentId, List<List<Prepared>> prepared) {
    LocalDateTime now = Times.now(clock);
    PageKind kind = PageKind.valueOf(seed.kind());
    Page page = new Page();
    page.setSite(Site.valueOf(seed.site()));
    page.setPath(kind == PageKind.LINK ? "/_link/seed-" + UUID.randomUUID() : seed.path());
    page.setKind(kind);
    page.setLinkTarget(seed.linkTarget());
    page.setParentId(parentId);
    page.setTitle(seed.title());
    page.setMenuLabel(seed.menuLabel());
    page.setShowInMenu(seed.showInMenu());
    page.setSortOrder(seed.sortOrder());
    page.setMetaDescription(seed.metaDescription());
    page.setState(PageState.PUBLISHED);
    // Pages laid out in code keep their built-in layout until an ADMIN switches it off (layout spec, Requirement 14).
    page.setBuiltInLayout(kind == PageKind.CONTENT && BuiltInLayout.startsBuiltIn(seed.path()));
    page.setCreatedAt(now);
    page.setUpdatedAt(now);
    return pages.save(page)
        .flatMap(saved -> {
          if (kind != PageKind.LINK) {
            return Mono.just(saved);
          }
          saved.setPath(PagePaths.linkPlaceholder(saved.getId()));
          return pages.save(saved);
        })
        .flatMap(saved -> Flux.range(0, seed.tabs().size())
            .concatMap(i -> writeTab(saved.getId(), seed.tabs().get(i), prepared.get(i), now))
            .then(Mono.just(saved)));
  }

  private Mono<Void> writeTab(Long pageId, SeedModel.SeedTab seed, List<Prepared> prepared, LocalDateTime now) {
    PageTab tab = new PageTab();
    tab.setPageId(pageId);
    tab.setSlug(seed.slug());
    tab.setTitle(seed.title());
    tab.setSortOrder(10);
    tab.setVisible(true);
    tab.setHasCodeContent(seed.hasCodeContent());
    tab.setCreatedAt(now);
    tab.setUpdatedAt(now);
    return tabs.save(tab).flatMap(savedTab -> Flux.fromIterable(prepared).concatMap(p -> {
      SeedModel.SeedSection s = p.seed();
      PageSection section = new PageSection();
      section.setTabId(savedTab.getId());
      section.setPlacement(Placement.valueOf(s.placement()));
      section.setSortOrder(s.sortOrder());
      section.setHeading(s.heading());
      section.setBody(p.valid().json());
      section.setVisible(s.visible());
      section.setCreatedAt(now);
      section.setUpdatedAt(now);
      return sections.save(section).flatMap(saved -> usage.replace(saved.getId(), p.valid().mediaIds()));
    }).then());
  }

  /** Replaces {@code mediaRef} (a seed image file name) by the {@code mediaId} of its Media record. */
  static void resolveMedia(JsonNode node, Map<String, Long> mediaIds) {
    if (node.isObject()) {
      JsonNode attrs = node.get("attrs");
      if (node.path("type").isString() && "image".equals(node.path("type").stringValue()) && attrs != null && attrs.has("mediaRef")) {
        String ref = attrs.get("mediaRef").stringValue();
        Long id = mediaIds.get(ref);
        if (id == null) {
          throw new IllegalStateException("an image refers to " + ref + ", which is not in media.json");
        }
        ((ObjectNode) attrs).remove("mediaRef");
        ((ObjectNode) attrs).put("mediaId", id);
      }
    }
    for (JsonNode child : node) {
      resolveMedia(child, mediaIds);
    }
  }

  private static String describe(SeedModel.SeedPage page) {
    return page.path() != null ? page.path() : "link '" + page.menuLabel() + "'";
  }
}