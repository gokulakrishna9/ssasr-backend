package com.ssasr.cms.page;

import com.ssasr.cms.common.time.Times;
import java.time.Instant;
import java.util.List;

public record TabDetailView(
    long id,
    String slug,
    String title,
    int sortOrder,
    boolean visible,
    boolean hasCodeContent,
    String pageTitle,
    boolean builtInLayout,
    long version,
    Instant updatedAt,
    List<SectionView> sections) {

  public static TabDetailView of(PageTab t, List<SectionView> sections) {
    return new TabDetailView(t.getId(), t.getSlug(), t.getTitle(), t.getSortOrder(), t.isVisible(), t.isHasCodeContent(),
        t.getPageTitle(), t.isBuiltInLayout(), t.getVersion(), Times.instant(t.getUpdatedAt()), sections);
  }
}