package com.ssasr.cms.chrome;

import java.time.LocalDateTime;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * One copy of the header and footer: the draft or the published one (layout spec, Requirement 15.7). {@code content}
 * is the normalised JSON of {@link SiteChromeSchema}. A row without a version is new, so {@code save} inserts it.
 */
@Table("site_chrome")
public class SiteChrome {
  public static final String DRAFT = "DRAFT";
  public static final String PUBLISHED = "PUBLISHED";

  @Id
  private String state;
  private String content;
  @Version
  private Long version;
  private LocalDateTime updatedAt;
  private Long updatedBy;

  public static SiteChrome of(String state, String content, LocalDateTime now, Long userId) {
    SiteChrome c = new SiteChrome();
    c.state = state;
    c.content = content;
    c.updatedAt = now;
    c.updatedBy = userId;
    return c;
  }

  public String getState() {
    return state;
  }

  public void setState(String state) {
    this.state = state;
  }

  public String getContent() {
    return content;
  }

  public void setContent(String content) {
    this.content = content;
  }

  public Long getVersion() {
    return version;
  }

  public void setVersion(Long version) {
    this.version = version;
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
}
