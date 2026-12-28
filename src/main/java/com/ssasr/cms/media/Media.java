package com.ssasr.cms.media;

import java.time.LocalDateTime;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/** An uploaded image. Visitors see it only when {@code copyrightCleared} is true. Timestamps are UTC. */
@Table("media")
public class Media {

  @Id
  private Long id;

  private String fileName;
  private String originalName;
  private String contentType;
  private int sizeBytes;
  private Integer width;
  private Integer height;
  private String altText;
  private String caption;
  private String credit;
  private boolean copyrightCleared;
  private String copyrightNote;
  @Version
  private Long version;

  private LocalDateTime createdAt;
  private Long createdBy;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getFileName() {
    return fileName;
  }

  public void setFileName(String fileName) {
    this.fileName = fileName;
  }

  public String getOriginalName() {
    return originalName;
  }

  public void setOriginalName(String originalName) {
    this.originalName = originalName;
  }

  public String getContentType() {
    return contentType;
  }

  public void setContentType(String contentType) {
    this.contentType = contentType;
  }

  public int getSizeBytes() {
    return sizeBytes;
  }

  public void setSizeBytes(int sizeBytes) {
    this.sizeBytes = sizeBytes;
  }

  public Integer getWidth() {
    return width;
  }

  public void setWidth(Integer width) {
    this.width = width;
  }

  public Integer getHeight() {
    return height;
  }

  public void setHeight(Integer height) {
    this.height = height;
  }

  public String getAltText() {
    return altText;
  }

  public void setAltText(String altText) {
    this.altText = altText;
  }

  public String getCaption() {
    return caption;
  }

  public void setCaption(String caption) {
    this.caption = caption;
  }

  public String getCredit() {
    return credit;
  }

  public void setCredit(String credit) {
    this.credit = credit;
  }

  public boolean isCopyrightCleared() {
    return copyrightCleared;
  }

  public void setCopyrightCleared(boolean copyrightCleared) {
    this.copyrightCleared = copyrightCleared;
  }

  public String getCopyrightNote() {
    return copyrightNote;
  }

  public void setCopyrightNote(String copyrightNote) {
    this.copyrightNote = copyrightNote;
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

  public Long getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(Long createdBy) {
    this.createdBy = createdBy;
  }
}
