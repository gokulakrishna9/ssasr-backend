package com.ssasr.cms.common.paging;

import java.util.List;
import java.util.function.Function;

/** A page of results: the shape of every list endpoint. */
public record PageResponse<T>(List<T> items, int page, int size, long totalElements) {

  public static <T> PageResponse<T> of(List<T> items, PageParams params, long total) {
    return new PageResponse<>(items, params.page(), params.size(), total);
  }

  public <R> PageResponse<R> map(Function<T, R> mapper) {
    return new PageResponse<>(items.stream().map(mapper).toList(), page, size, totalElements);
  }
}
