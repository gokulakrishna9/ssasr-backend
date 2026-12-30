package com.ssasr.cms.page;

import com.ssasr.cms.common.time.Times;
import java.time.Instant;

public record TabView(
    long id,
    long pageId,
    String slug,
    String title,
    int sortOrder,
    boolean visible,
    boolean hasCodeContent,
    String pageTitle,
    boolean builtInLayout,
    long version,
    Instant updatedAt) {

  public static TabView of(PageTab t) {
    return new TabView(t.getId(), t.getPageId(), t.getSlug(), t.getTitle(), t.getSortOrder(), t.isVisible(),
        t.isHasCodeContent(), t.getPageTitle(), t.isBuiltInLayout(), t.getVersion(), Times.instant(t.getUpdatedAt()));
  }
}