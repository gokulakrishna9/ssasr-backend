package com.ssasr.cms.component;

import static com.ssasr.cms.component.ConfigSchema.media;
import static com.ssasr.cms.component.ConfigSchema.object;
import static com.ssasr.cms.component.ConfigSchema.oneOf;
import static com.ssasr.cms.component.ConfigSchema.required;

import com.ssasr.cms.media.MediaKind;
import org.springframework.stereotype.Component;

/**
 * One PDF document of the media library, shown inside the page by the website's viewer (layout spec, Requirement
 * 13.15). A document that is missing or not cleared stays in the public form as null, and the website shows
 * "Document missing" in its place (Requirement 13.16).
 */
@Component
public class PdfComponent implements ComponentType {
  public static final String NAME = "PDF";

  /** The height of the viewer. */
  public enum Height {
    SHORT,
    MEDIUM,
    TALL
  }

  private static final ConfigSchema.ObjectSpec SCHEMA = object(
      required("document", media(MediaKind.DOCUMENT, ConfigSchema.OnMissing.NULL)),
      required("height", oneOf(Height.class)));

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public ConfigSchema.ObjectSpec schema() {
    return SCHEMA;
  }
}
