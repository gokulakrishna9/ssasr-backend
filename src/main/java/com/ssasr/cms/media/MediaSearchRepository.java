package com.ssasr.cms.media;

import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.common.paging.PageResponse;
import com.ssasr.cms.common.paging.SqlLike;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** The admin media library: newest first, optionally by clearance and kind, optionally a text match. */
@Repository
public class MediaSearchRepository {

  private final R2dbcEntityTemplate template;

  public MediaSearchRepository(R2dbcEntityTemplate template) {
    this.template = template;
  }

  /**
   * @param cleared {@code null} for all, {@code true} for cleared images only, {@code false} for uncleared only
   * @param kind    {@code null} for every kind
   * @param q       contains-match on the original file name, alt text, caption and title; may be null
   */
  public Mono<PageResponse<Media>> search(Boolean cleared, MediaKind kind, String q, PageParams params) {
    Criteria criteria = Criteria.empty();
    if (cleared != null) {
      criteria = criteria.and("copyrightCleared").is(cleared);
    }
    if (kind != null) {
      criteria = criteria.and("kind").is(kind.name());
    }
    if (q != null && !q.isBlank()) {
      String pattern = SqlLike.contains(q);
      criteria = criteria.and(Criteria.where("originalName").like(pattern)
          .or("altText").like(pattern)
          .or("caption").like(pattern)
          .or("title").like(pattern));
    }
    Query filter = Query.query(criteria);
    Sort newestFirst = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    Mono<List<Media>> items = template.select(Media.class)
        .matching(filter.sort(newestFirst).limit(params.size()).offset(params.offset()))
        .all().collectList();
    Mono<Long> total = template.count(filter, Media.class);
    return Mono.zip(items, total).map(t -> PageResponse.of(t.getT1(), params, t.getT2()));
  }
}
