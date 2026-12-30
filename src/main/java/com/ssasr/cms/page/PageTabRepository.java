package com.ssasr.cms.page;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PageTabRepository extends ReactiveCrudRepository<PageTab, Long> {

  Flux<PageTab> findByPageIdOrderBySortOrderAscIdAsc(Long pageId);

  Flux<PageTab> findByPageIdAndVisibleOrderBySortOrderAscIdAsc(Long pageId, boolean visible);

  Mono<PageTab> findByPageIdAndSlug(Long pageId, String slug);

  Mono<Boolean> existsByPageIdAndSlug(Long pageId, String slug);

  Mono<Long> countByPageId(Long pageId);

  Mono<Boolean> existsByLegacyPath(String legacyPath);

  /** Reordering renumbers without changing the version, so an editor who has a tab open is not told it changed. */
  @Modifying
  @Query("UPDATE page_tab SET sort_order = :sortOrder WHERE id = :id")
  Mono<Integer> setSortOrder(@Param("id") Long id, @Param("sortOrder") int sortOrder);

  /** 0 when the page has no tab yet. New tabs are appended after it. */
  @Query("SELECT COALESCE(MAX(sort_order), 0) FROM page_tab WHERE page_id = :pageId")
  Mono<Integer> maxSortOrder(@Param("pageId") Long pageId);
}
