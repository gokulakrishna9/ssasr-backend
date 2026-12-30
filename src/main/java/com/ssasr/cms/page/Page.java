package com.ssasr.cms.page;

import java.time.LocalDateTime;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/** A website page, or a menu group or link. {@code parentId} is the menu parent, not a URL parent. Timestamps are UTC. */
@Table("page")
public class Page {

  @Id
  private Long id;

  private Site site;
  private String path;
  private PageKind kind;
  private String linkTarget;
  private Long parentId;
  private String title;
  private String menuLabel;
  private boolean showInMenu;
  private int sortOrder;
  private String metaDescription;
  private PageState state;
  @Column("tab_style")
  private TabStyle tabStyle = TabStyle.STANDARD;
  /** Shows the built-in layout and text instead of the sections (Requirement 14, BuiltInLayout). */
  @Column("built_in_layout")
  private boolean builtInLayout;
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

  public Site getSite() {
    return site;
  }

  public void setSite(Site site) {
    this.site = site;
  }

  public String getPath() {
    return path;
  }

  public void setPath(String path) {
    this.path = path;
  }

  public PageKind getKind() {
    return kind;
  }

  public void setKind(PageKind kind) {
    this.kind = kind;
  }

  public String getLinkTarget() {
    return linkTarget;
  }

  public void setLinkTarget(String linkTarget) {
    this.linkTarget = linkTarget;
  }

  public Long getParentId() {
    return parentId;
  }

  public void setParentId(Long parentId) {
    this.parentId = parentId;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getMenuLabel() {
    return menuLabel;
  }

  public void setMenuLabel(String menuLabel) {
    this.menuLabel = menuLabel;
  }

  public boolean isShowInMenu() {
    return showInMenu;
  }

  public void setShowInMenu(boolean showInMenu) {
    this.showInMenu = showInMenu;
  }

  public int getSortOrder() {
    return sortOrder;
  }

  public void setSortOrder(int sortOrder) {
    this.sortOrder = sortOrder;
  }

  public String getMetaDescription() {
    return metaDescription;
  }

  public void setMetaDescription(String metaDescription) {
    this.metaDescription = metaDescription;
  }

  public PageState getState() {
    return state;
  }

  public void setState(PageState state) {
    this.state = state;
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

  public TabStyle getTabStyle() {
    return tabStyle;
  }

  public void setTabStyle(TabStyle tabStyle) {
    this.tabStyle = tabStyle;
  }

  public boolean isBuiltInLayout() {
    return builtInLayout;
  }

  public void setBuiltInLayout(boolean builtInLayout) {
    this.builtInLayout = builtInLayout;
  }}
