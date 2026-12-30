package com.ssasr.cms.page;

import java.time.LocalDateTime;
import java.util.Collection;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PageRepository extends ReactiveCrudRepository<Page, Long> {

  Mono<Page> findByPath(String path);

  Mono<Boolean> existsByPath(String path);

  Mono<Boolean> existsByParentId(Long parentId);

  /** The public lookup: a page that is not PUBLISHED is not found. */
  Mono<Page> findByPathAndState(String path, PageState state);

  Flux<Page> findByParentIdOrderBySortOrderAscIdAsc(Long parentId);

  Mono<Boolean> existsByParentIdAndState(Long parentId, PageState state);

  /** All pages of one state that appear in the menu; the navigation tree is built from these in memory. */
  Flux<Page> findByStateAndShowInMenu(PageState state, boolean showInMenu);

  /** Where a GROUP page redirects: its first Published child that has a URL of its own (not a LINK). */
  @Query("""
      SELECT * FROM page
      WHERE parent_id = :parentId AND state = 'PUBLISHED' AND kind <> 'LINK'
      ORDER BY sort_order, id
      LIMIT 1""")
  Mono<Page> findFirstPublishedChild(@Param("parentId") Long parentId);

  /** Marks a page as changed without touching its version: sections, tabs and images change what the page shows. */
  @Modifying
  @Query("UPDATE page SET updated_at = :now WHERE id = :id")
  Mono<Integer> touch(@Param("id") Long id, @Param("now") LocalDateTime now);

  @Modifying
  @Query("UPDATE page SET updated_at = :now WHERE id IN (:ids)")
  Mono<Integer> touchAll(@Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);
}
