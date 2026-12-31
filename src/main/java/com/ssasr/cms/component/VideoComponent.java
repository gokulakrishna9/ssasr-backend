package com.ssasr.cms.component;

import static com.ssasr.cms.component.ConfigSchema.bool;
import static com.ssasr.cms.component.ConfigSchema.media;
import static com.ssasr.cms.component.ConfigSchema.object;
import static com.ssasr.cms.component.ConfigSchema.required;

import com.ssasr.cms.media.MediaKind;
import org.springframework.stereotype.Component;

/**
 * One video of the media library on a page (layout spec, Requirement 12.6). Autoplay is always muted on the website.
 * A video that is missing or not cleared stays in the public form as null, and the website shows "Video missing" in
 * its place (Requirement 12.7).
 */
@Component
public class VideoComponent implements ComponentType {
  public static final String NAME = "VIDEO";

  private static final ConfigSchema.ObjectSpec SCHEMA = object(
      required("video", media(MediaKind.VIDEO, ConfigSchema.OnMissing.NULL)),
      required("autoplay", bool()),
      required("loop", bool()));

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public ConfigSchema.ObjectSpec schema() {
    return SCHEMA;
  }
}
