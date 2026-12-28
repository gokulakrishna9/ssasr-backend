package com.ssasr.cms.page;

import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.common.paging.PageResponse;
import com.ssasr.cms.common.paging.SqlLike;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** The admin page list: optional filters, a fixed set of sort fields, one page of results plus the total. */
@Repository
public class PageSearchRepository {

  private final R2dbcEntityTemplate template;

  public PageSearchRepository(R2dbcEntityTemplate template) {
    this.template = template;
  }

  public Mono<PageResponse<Page>> search(PageSearch search, PageParams params) {
    Criteria criteria = Criteria.empty();
    if (search.site() != null) {
      criteria = criteria.and("site").is(search.site().name());
    }
    if (search.state() != null) {
      criteria = criteria.and("state").is(search.state().name());
    }
    if (search.kind() != null) {
      criteria = criteria.and("kind").is(search.kind().name());
    }
    if (search.q() != null && !search.q().isBlank()) {
      criteria = criteria.and("title").like(SqlLike.contains(search.q()));
    }

    Sort.Direction direction = search.descending() ? Sort.Direction.DESC : Sort.Direction.ASC;
    // The id tie-breaker keeps the order stable between pages.
    Sort sort = Sort.by(new Sort.Order(direction, search.sort().property()), Sort.Order.asc("id"));
    Query filter = Query.query(criteria);

    Mono<java.util.List<Page>> items = template.select(Page.class)
        .matching(filter.sort(sort).limit(params.size()).offset(params.offset()))
        .all().collectList();
    Mono<Long> total = template.count(filter, Page.class);
    return Mono.zip(items, total).map(t -> PageResponse.of(t.getT1(), params, t.getT2()));
  }
}
