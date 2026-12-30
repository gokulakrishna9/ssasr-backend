package com.ssasr.cms.page;

import java.time.LocalDateTime;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/** A named group of sections on a page. Timestamps are UTC. */
@Table("page_tab")
public class PageTab {

  @Id
  private Long id;

  private Long pageId;
  private String slug;
  private String title;
  private int sortOrder;
  private boolean visible;
  private boolean hasCodeContent;
  /** Title of the sub-page this tab was made from; the website's browser title for the tab (Requirement 17.8). */
  @Column("page_title")
  private String pageTitle;
  /** The tab shows the built-in layout of the sub-page it was made from (Requirement 17.10). */
  @Column("built_in_layout")
  private boolean builtInLayout;
  /** The old address of that sub-page; the seed does not create a page at it again. */
  @Column("legacy_path")
  private String legacyPath;

  @Version
  private Long version;

  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
  private Long updatedBy;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getPageId() {
    return pageId;
  }

  public void setPageId(Long pageId) {
    this.pageId = pageId;
  }

  public String getSlug() {
    return slug;
  }

  public void setSlug(String slug) {
    this.slug = slug;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public int getSortOrder() {
    return sortOrder;
  }

  public void setSortOrder(int sortOrder) {
    this.sortOrder = sortOrder;
  }

  public boolean isVisible() {
    return visible;
  }

  public void setVisible(boolean visible) {
    this.visible = visible;
  }

  public boolean isHasCodeContent() {
    return hasCodeContent;
  }

  public void setHasCodeContent(boolean hasCodeContent) {
    this.hasCodeContent = hasCodeContent;
  }

  public Long getVersion() {
    return version;
  }

  public void setVersion(Long version) {
    this.version = version;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }

  public Long getUpdatedBy() {
    return updatedBy;
  }

  public void setUpdatedBy(Long updatedBy) {
    this.updatedBy = updatedBy;
  }

  public String getPageTitle() {
    return pageTitle;
  }

  public void setPageTitle(String pageTitle) {
    this.pageTitle = pageTitle;
  }

  public boolean isBuiltInLayout() {
    return builtInLayout;
  }

  public void setBuiltInLayout(boolean builtInLayout) {
    this.builtInLayout = builtInLayout;
  }

  public String getLegacyPath() {
    return legacyPath;
  }

  public void setLegacyPath(String legacyPath) {
    this.legacyPath = legacyPath;
  }
}
