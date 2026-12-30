package com.ssasr.cms.page;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PageSectionRepository extends ReactiveCrudRepository<PageSection, Long> {

  /** TOP before BOTTOM (MySQL sorts an ENUM by its declared order), then by sort_order. */
  Flux<PageSection> findByTabIdOrderByPlacementAscSortOrderAscIdAsc(Long tabId);

  Flux<PageSection> findByTabIdAndPlacementOrderBySortOrderAscIdAsc(Long tabId, Placement placement);

  Mono<Long> countByTabId(Long tabId);

  /** Moves every section of a tab to another tab (the conversion of sub-pages, NavigationFlattener). */
  @Modifying
  @Query("UPDATE page_section SET tab_id = :to WHERE tab_id = :from")
  Mono<Integer> moveToTab(@Param("from") Long from, @Param("to") Long to);

  /** Reordering renumbers without changing the version. */
  @Modifying
  @Query("UPDATE page_section SET sort_order = :sortOrder WHERE id = :id")
  Mono<Integer> setSortOrder(@Param("id") Long id, @Param("sortOrder") int sortOrder);

  @Query("SELECT COALESCE(MAX(sort_order), 0) FROM page_section WHERE tab_id = :tabId AND placement = :placement")
  Mono<Integer> maxSortOrder(@Param("tabId") Long tabId, @Param("placement") String placement);

  /** Every section of a page, in page order: tab order, then TOP before BOTTOM, then section order. For the admin editor. */
  @Query("""
      SELECT s.* FROM page_section s
      JOIN page_tab t ON t.id = s.tab_id
      WHERE t.page_id = :pageId
      ORDER BY t.sort_order, t.id, s.placement, s.sort_order, s.id""")
  Flux<PageSection> findAllByPageId(@Param("pageId") Long pageId);

  /** What a Visitor may see: visible sections of visible tabs, in page order. */
  @Query("""
      SELECT s.* FROM page_section s
      JOIN page_tab t ON t.id = s.tab_id
      WHERE t.page_id = :pageId AND t.visible = TRUE AND s.visible = TRUE
      ORDER BY t.sort_order, t.id, s.placement, s.sort_order, s.id""")
  Flux<PageSection> findVisibleByPageId(@Param("pageId") Long pageId);
}
