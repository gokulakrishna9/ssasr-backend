package com.ssasr.cms.component;

import com.ssasr.cms.media.MediaKind;
import static com.ssasr.cms.component.ConfigSchema.bool;
import static com.ssasr.cms.component.ConfigSchema.integer;
import static com.ssasr.cms.component.ConfigSchema.link;
import static com.ssasr.cms.component.ConfigSchema.list;
import static com.ssasr.cms.component.ConfigSchema.media;
import static com.ssasr.cms.component.ConfigSchema.object;
import static com.ssasr.cms.component.ConfigSchema.oneOf;
import static com.ssasr.cms.component.ConfigSchema.optional;
import static com.ssasr.cms.component.ConfigSchema.required;
import static com.ssasr.cms.component.ConfigSchema.text;

import java.util.Optional;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * A carousel of images (layout spec, Requirement 11.13 to 11.16) in one of the pre-configured presets. The website
 * draws each preset (`web/src/cms/components/carousel/presets.ts`); the backend only knows their names.
 */
@Component
public class CarouselComponent implements ComponentType {
  public static final String NAME = "CAROUSEL";

  /** The pre-configured looks (owner, Q8). */
  public enum Preset {
    HERO,
    GALLERY,
    CARDS,
    THUMBNAILS
  }

  public static final int MAX_SLIDES = 20;

  private static final ConfigSchema.ObjectSpec SCHEMA = object(
      required("preset", oneOf(Preset.class)),
      required("autoplay", bool()),
      optional("intervalSeconds", integer(3, 15)),
      required("slides", list(object(
          required("image", media(MediaKind.IMAGE, ConfigSchema.OnMissing.DROP_ITEM)),
          optional("caption", text(300).visible()),
          optional("link", link())), 1, MAX_SLIDES)));

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public ConfigSchema.ObjectSpec schema() {
    return SCHEMA;
  }

  /** An interval means nothing without autoplay, so it is refused there instead of being kept unseen. */
  @Override
  public Optional<ComponentValidator.Invalid> check(JsonNode config) {
    if (config.has("intervalSeconds") && !config.get("autoplay").booleanValue()) {
      return Optional.of(new ComponentValidator.Invalid("intervalSeconds", "is only used when autoplay is on"));
    }
    return Optional.empty();
  }
}
