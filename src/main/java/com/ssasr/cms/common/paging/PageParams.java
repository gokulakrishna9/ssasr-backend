package com.ssasr.cms.common.paging;

import com.ssasr.cms.common.error.FieldProblem;
import com.ssasr.cms.common.error.InvalidRequestException;
import java.util.ArrayList;
import java.util.List;

/** Validated {@code page} (from 0) and {@code size} (1 to 100, default 20) query parameters. */
public record PageParams(int page, int size) {

  public static final int DEFAULT_SIZE = 20;
  public static final int MAX_SIZE = 100;

  public static PageParams of(Integer page, Integer size) {
    int p = page == null ? 0 : page;
    int s = size == null ? DEFAULT_SIZE : size;
    List<FieldProblem> errors = new ArrayList<>();
    if (p < 0) {
      errors.add(new FieldProblem("page", "must be 0 or more"));
    }
    if (s < 1 || s > MAX_SIZE) {
      errors.add(new FieldProblem("size", "must be between 1 and " + MAX_SIZE));
    }
    if (!errors.isEmpty()) {
      throw new InvalidRequestException(errors);
    }
    return new PageParams(p, s);
  }

  public long offset() {
    return (long) page * size;
  }
}
