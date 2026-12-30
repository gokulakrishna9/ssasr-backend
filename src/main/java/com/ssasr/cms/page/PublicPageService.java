package com.ssasr.cms.page;

import com.ssasr.cms.common.error.NotFoundException;
import com.ssasr.cms.component.PublicComponentAssembler;
import com.ssasr.cms.richtext.PublicBodyAssembler;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

/**
 * The page a Visitor asks for by path (Requirement 5). Whatever the reason a path is not served (unknown, DRAFT,
 * ARCHIVED, a LINK, a GROUP with nothing to go to), the answer is the same 404.
 */
@Service
public class PublicPageService {
  private static final String NOT_FOUND = "Page not found.";

  private final PageRepository pages;
  private final PageTabRepository tabs;
  private final PageSectionRepository sections;
  private final PublicBodyAssembler assembler;
  private final PublicComponentAssembler components;

  public PublicPageService(PageRepository pages, PageTabRepository tabs, PageSectionRepository sections, PublicBodyAssembler assembler,
      PublicComponentAssembler components) {
    this.pages = pages;
    this.tabs = tabs;
    this.sections = sections;
    this.assembler = assembler;
    this.components = components;
  }

  /**
   * @param clientHasCurrent tells whether the client's {@code If-None-Match} names the given tag; when it does, the
   *                         sections are not read
   */
  public Mono<Served<PublicPage>> find(String requestedPath, Predicate<String> clientHasCurrent) {
    String path = normalise(requestedPath);
    if (path == null) {
      return Mono.error(new NotFoundException(NOT_FOUND));
    }
    return pages.findByPathAndState(path, PageState.PUBLISHED)
        // the database compares without case or accents; a public address is exact
        .filter(page -> page.getPath().equals(path) && PublicPages.servable(page))
        .switchIfEmpty(Mono.error(new NotFoundException(NOT_FOUND)))
        .flatMap(page -> page.getKind() == PageKind.GROUP ? group(page, clientHasCurrent) : content(page, clientHasCurrent));
  }

  private Mono<Served<PublicPage>> group(Page group, Predicate<String> clientHasCurrent) {
    return pages.findFirstPublishedChild(group.getId())
        .switchIfEmpty(Mono.error(new NotFoundException(NOT_FOUND)))
        .map(child -> {
          String etag = PublicPages.etag(group, child);
          return new Served<>(etag, clientHasCurrent.test(etag) ? null : PublicPages.group(group, child.getPath()));
        });
  }

  private Mono<Served<PublicPage>> content(Page page, Predicate<String> clientHasCurrent) {
    String etag = PublicPages.etag(page);
    if (clientHasCurrent.test(etag)) {
      return Mono.just(new Served<>(etag, null));
    }
    return Mono.zip(tabs.findByPageIdOrderBySortOrderAscIdAsc(page.getId()).collectList(),
            sections.findAllByPageId(page.getId()).collectList())
        .flatMap(t -> {
          List<PublicPages.VisibleTab> visible = PublicPages.visibleTabs(t.getT1(), t.getT2());
          List<PageSection> shown = visible.stream().flatMap(v -> v.sections().stream()).toList();
          List<PageSection> texts = shown.stream().filter(s -> s.getKind() != SectionKind.COMPONENT).toList();
          List<PageSection> widgets = shown.stream().filter(s -> s.getKind() == SectionKind.COMPONENT).toList();
          List<JsonNode> stored = texts.stream().map(s -> SectionView.parseBody(s.getBody())).toList();
          List<PublicComponentAssembler.Stored> storedComponents = widgets.stream()
              .map(s -> new PublicComponentAssembler.Stored(s.getComponentType(), SectionView.parseBody(s.getComponentConfig()))).toList();
          return Mono.zip(assembler.assembleAll(stored), components.assembleAll(storedComponents)).map(assembled -> {
            Map<Long, JsonNode> bodies = new HashMap<>();
            for (int i = 0; i < texts.size(); i++) {
              bodies.put(texts.get(i).getId(), assembled.getT1().get(i));
            }
            Map<Long, JsonNode> configs = new HashMap<>();
            for (int i = 0; i < widgets.size(); i++) {
              JsonNode config = assembled.getT2().get(i);
              if (config != null) {
                configs.put(widgets.get(i).getId(), config);
              }
            }
            return new Served<>(etag, PublicPages.content(page, visible, bodies, configs));
          });
        });
  }

  /** The path as stored, or null when it cannot be a page path. A single trailing slash is ignored. */
  static String normalise(String requested) {
    if (requested == null || requested.isBlank() || requested.charAt(0) != '/' || requested.length() > PagePaths.MAX_PATH + 1) {
      return null;
    }
    return requested.length() > 1 && requested.endsWith("/") ? requested.substring(0, requested.length() - 1) : requested;
  }
}