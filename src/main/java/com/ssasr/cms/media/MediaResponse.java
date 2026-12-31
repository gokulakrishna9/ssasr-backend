package com.ssasr.cms.media;

import com.ssasr.cms.common.time.Times;
import java.time.Instant;

/**
 * A media file as the admin interface sees it. The stored file name is not included. {@code url} is the public
 * address and is present only when the file is cleared; {@code adminUrl} always works for a signed-in user.
 */
public record MediaResponse(
    long id,
    MediaKind kind,
    String contentType,
    long sizeBytes,
    Integer width,
    Integer height,
    String originalName,
    String altText,
    String caption,
    String credit,
    /** The name of a video or document (layout spec, Requirement 12.4). */
    String title,
    String description,
    Long posterMediaId,
    /** The key built-in pages look the file up by (Requirement 12.8). */
    String key,
    boolean copyrightCleared,
    String copyrightNote,
    long version,
    Instant createdAt,
    String url,
    String adminUrl) {

  public static MediaResponse of(Media m) {
    return new MediaResponse(m.getId(), m.getKind(), m.getContentType(), m.getSizeBytes(), m.getWidth(), m.getHeight(),
        m.getOriginalName(), m.getAltText(), m.getCaption(), m.getCredit(), m.getTitle(), m.getDescription(),
        m.getPosterMediaId(), m.getMediaKey(), m.isCopyrightCleared(), m.getCopyrightNote(), m.getVersion(),
        Times.instant(m.getCreatedAt()),
        m.isCopyrightCleared() ? MediaService.PUBLIC_URL + m.getId() : null,
        "/api/v1/admin/media/" + m.getId() + "/file");
  }
}
