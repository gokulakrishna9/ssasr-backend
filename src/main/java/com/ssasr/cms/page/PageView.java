package com.ssasr.cms.page;

import com.ssasr.cms.common.time.Times;
import java.time.Instant;

/** A page without its tabs. {@code version} is what an update must send back. */
public record PageView(
    long id,
    Site site,
    String path,
    PageKind kind,
    String linkTarget,
    Long parentId,
    String title,
    String menuLabel,
    boolean showInMenu,
    int sortOrder,
    String metaDescription,
    PageState state,
    TabStyle tabStyle,
    boolean builtInLayout,
    long version,
    Instant createdAt,
    Instant updatedAt,
    Long updatedBy) {

  public static PageView of(Page p) {
    return new PageView(p.getId(), p.getSite(), p.getPath(), p.getKind(), p.getLinkTarget(), p.getParentId(), p.getTitle(),
        p.getMenuLabel(), p.isShowInMenu(), p.getSortOrder(), p.getMetaDescription(), p.getState(), p.getTabStyle(), p.isBuiltInLayout(), p.getVersion(),
        Times.instant(p.getCreatedAt()), Times.instant(p.getUpdatedAt()), p.getUpdatedBy());
  }
}