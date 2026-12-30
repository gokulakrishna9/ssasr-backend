package com.ssasr.cms.page;

import java.time.LocalDateTime;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * One heading and either a rich-text body (TipTap JSON) or a component (a registered type and its configuration as
 * JSON) in a tab. Timestamps are UTC.
 */
@Table("page_section")
public class PageSection {

  @Id
  private Long id;

  private Long tabId;
  private Placement placement;
  private int sortOrder;
  private SectionKind kind = SectionKind.TEXT;
  private String heading;
  /** The TipTap document of a TEXT section; null for a COMPONENT. */
  private String body;
  /** The registered type of a COMPONENT section (for example CAROUSEL); null for TEXT. */
  private String componentType;
  /** The normalised configuration of a COMPONENT section; null for TEXT. */
  private String componentConfig;
  private boolean visible;
  // Layout on the grid of the tab (Requirement 8, SectionLayout). Defaults in V5: 12, 12, 12, 12, new row, PLAIN.
  @Column("w_xs")
  private int wXs = 12;
  @Column("w_sm")
  private int wSm = 12;
  @Column("w_md")
  private int wMd = 12;
  @Column("w_lg")
  private int wLg = 12;
  @Column("new_row")
  private boolean newRow = true;
  @Column("card_style")
  private CardStyle cardStyle = CardStyle.PLAIN;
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

  public Long getTabId() {
    return tabId;
  }

  public void setTabId(Long tabId) {
    this.tabId = tabId;
  }

  public Placement getPlacement() {
    return placement;
  }

  public void setPlacement(Placement placement) {
    this.placement = placement;
  }

  public int getSortOrder() {
    return sortOrder;
  }

  public void setSortOrder(int sortOrder) {
    this.sortOrder = sortOrder;
  }

  public String getHeading() {
    return heading;
  }

  public void setHeading(String heading) {
    this.heading = heading;
  }

  public String getBody() {
    return body;
  }

  public void setBody(String body) {
    this.body = body;
  }

  public SectionKind getKind() {
    return kind;
  }

  public void setKind(SectionKind kind) {
    this.kind = kind;
  }

  public String getComponentType() {
    return componentType;
  }

  public void setComponentType(String componentType) {
    this.componentType = componentType;
  }

  public String getComponentConfig() {
    return componentConfig;
  }

  public void setComponentConfig(String componentConfig) {
    this.componentConfig = componentConfig;
  }

  public boolean isVisible() {
    return visible;
  }

  public void setVisible(boolean visible) {
    this.visible = visible;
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

  public int getWXs() {
    return wXs;
  }

  public void setWXs(int wXs) {
    this.wXs = wXs;
  }

  public int getWSm() {
    return wSm;
  }

  public void setWSm(int wSm) {
    this.wSm = wSm;
  }

  public int getWMd() {
    return wMd;
  }

  public void setWMd(int wMd) {
    this.wMd = wMd;
  }

  public int getWLg() {
    return wLg;
  }

  public void setWLg(int wLg) {
    this.wLg = wLg;
  }

  public boolean isNewRow() {
    return newRow;
  }

  public void setNewRow(boolean newRow) {
    this.newRow = newRow;
  }

  public CardStyle getCardStyle() {
    return cardStyle;
  }

  public void setCardStyle(CardStyle cardStyle) {
    this.cardStyle = cardStyle;
  }}
