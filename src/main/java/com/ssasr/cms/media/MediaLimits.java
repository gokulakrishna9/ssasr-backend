package com.ssasr.cms.media;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The size limits of the streaming upload (layout spec, Requirement 12.1 and 13). Images keep their own 5 MB limit
 * on the multipart upload.
 */
@Validated
@ConfigurationProperties("ssasr.media")
public record MediaLimits(
    /** Largest video in MB (SSASR_VIDEO_MAX_MB, owner Q11: 200). */
    @DefaultValue("200") @Min(1) @Max(4096) int videoMaxMb,
    /** Largest PDF document in MB. */
    @DefaultValue("20") @Min(1) @Max(1024) int documentMaxMb) {

  public static final MediaLimits DEFAULT = new MediaLimits(200, 20);

  public long maxBytes(MediaKind kind) {
    return switch (kind) {
      case VIDEO -> videoMaxMb * 1024L * 1024L;
      case DOCUMENT -> documentMaxMb * 1024L * 1024L;
      case IMAGE -> MediaService.MAX_BYTES;
    };
  }

  /** The most any upload on the streaming endpoint may be, before its kind is known. */
  public long largest() {
    return Math.max(maxBytes(MediaKind.VIDEO), maxBytes(MediaKind.DOCUMENT));
  }

  public int megabytes(MediaKind kind) {
    return switch (kind) {
      case VIDEO -> videoMaxMb;
      case DOCUMENT -> documentMaxMb;
      case IMAGE -> MediaService.MAX_BYTES / (1024 * 1024);
    };
  }
}
