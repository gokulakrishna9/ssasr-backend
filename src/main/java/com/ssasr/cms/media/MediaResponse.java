package com.ssasr.cms.media;

import com.ssasr.cms.common.time.Times;
import java.time.Instant;

/**
 * An image as the admin interface sees it. The stored file name is not included. {@code url} is the public
 * address and is present only when the image is cleared; {@code adminUrl} always works for a signed-in user.
 */
public record MediaResponse(
    long id,
    String contentType,
    int sizeBytes,
    Integer width,
    Integer height,
    String originalName,
    String altText,
    String caption,
    String credit,
    boolean copyrightCleared,
    String copyrightNote,
    long version,
    Instant createdAt,
    String url,
    String adminUrl) {

  public static MediaResponse of(Media m) {
    return new MediaResponse(m.getId(), m.getContentType(), m.getSizeBytes(), m.getWidth(), m.getHeight(),
        m.getOriginalName(), m.getAltText(), m.getCaption(), m.getCredit(), m.isCopyrightCleared(),
        m.getCopyrightNote(), m.getVersion(), Times.instant(m.getCreatedAt()),
        m.isCopyrightCleared() ? "/api/v1/media/" + m.getId() : null,
        "/api/v1/admin/media/" + m.getId() + "/file");
  }
}
