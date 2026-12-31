package com.ssasr.cms.chrome;

import static com.ssasr.cms.component.ConfigSchema.bool;
import static com.ssasr.cms.component.ConfigSchema.link;
import static com.ssasr.cms.component.ConfigSchema.list;
import static com.ssasr.cms.component.ConfigSchema.media;
import static com.ssasr.cms.component.ConfigSchema.object;
import static com.ssasr.cms.component.ConfigSchema.oneOf;
import static com.ssasr.cms.component.ConfigSchema.optional;
import static com.ssasr.cms.component.ConfigSchema.required;
import static com.ssasr.cms.component.ConfigSchema.text;
import static com.ssasr.cms.component.ConfigSchema.variant;
import static com.ssasr.cms.component.ConfigSchema.when;

import com.ssasr.cms.component.ComponentType;
import com.ssasr.cms.component.ComponentValidator;
import com.ssasr.cms.component.ConfigSchema;
import com.ssasr.cms.media.MediaKind;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/**
 * What the header and footer may hold (layout spec, Requirements 15.2, 15.3, 15.5): for each, an optional Logo, an
 * optional Title and an ordered list of Extra_Items, text labels or images, each shown or hidden. No HTML, CSS or
 * colours. It is checked by the component validator, so it is written as a component type; it is not a Spring bean
 * and is not in the component registry.
 */
public final class SiteChromeSchema implements ComponentType {
  public static final SiteChromeSchema INSTANCE = new SiteChromeSchema();

  public enum Height {
    SMALL,
    MEDIUM,
    LARGE
  }

  public enum TextStyle {
    TITLE,
    SUBTITLE,
    SMALL
  }

  public static final String HEADER = "header";
  public static final String FOOTER = "footer";
  public static final int MAX_HEADER_EXTRAS = 4;
  /** Six, so the footer row fits one line on desktop within its height budget (owner, D-1). */
  public static final int MAX_FOOTER_EXTRAS = 6;
  public static final int MAX_TEXT = 120;
  /** The content before anything is saved: both parts empty. */
  public static final String EMPTY = "{\"header\":{\"extras\":[]},\"footer\":{\"extras\":[]}}";

  private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{1,40}");

  private static final ConfigSchema.ObjectSpec LOGO = object(
      required("image", media(MediaKind.IMAGE, ConfigSchema.OnMissing.NULL)),
      required("height", oneOf(Height.class)),
      required("visible", bool()));

  private static final ConfigSchema.ObjectSpec TITLE = object(
      required("text", text(MAX_TEXT).visible()),
      required("visible", bool()));

  // The Logo and the Title link to the home page (Requirement 15.2), so they have no link field.
  private static final ConfigSchema.Variant ITEM = variant("kind",
      when("TEXT",
          required("id", text(40)),
          required("visible", bool()),
          required("text", text(MAX_TEXT).visible()),
          required("style", oneOf(TextStyle.class)),
          optional("link", link())),
      when("IMAGE",
          required("id", text(40)),
          required("visible", bool()),
          required("image", media(MediaKind.IMAGE, ConfigSchema.OnMissing.DROP_ITEM)),
          required("height", oneOf(Height.class)),
          optional("link", link())));

  private static ConfigSchema.ObjectSpec part(int maxExtras) {
    return object(
        optional("logo", LOGO),
        optional("title", TITLE),
        required("extras", list(ITEM, 0, maxExtras)));
  }

  private static final ConfigSchema.ObjectSpec SCHEMA = object(
      required(HEADER, part(MAX_HEADER_EXTRAS)),
      required(FOOTER, part(MAX_FOOTER_EXTRAS)));

  private SiteChromeSchema() {}

  @Override
  public String name() {
    return "SITE_CHROME";
  }

  @Override
  public ConfigSchema.ObjectSpec schema() {
    return SCHEMA;
  }

  /** Item ids are short names, unique within their part; the Title and the labels are one line. */
  @Override
  public Optional<ComponentValidator.Invalid> check(JsonNode content) {
    for (String part : new String[] {HEADER, FOOTER}) {
      JsonNode p = content.get(part);
      JsonNode title = p.get("title");
      if (title != null && title.get("text").stringValue().contains("\n")) {
        return Optional.of(new ComponentValidator.Invalid(part + ".title.text", "must be one line"));
      }
      Set<String> ids = new HashSet<>();
      JsonNode extras = p.get("extras");
      for (int i = 0; i < extras.size(); i++) {
        JsonNode item = extras.get(i);
        String at = part + ".extras[" + i + "]";
        String id = item.get("id").stringValue();
        if (!ID.matcher(id).matches()) {
          return Optional.of(new ComponentValidator.Invalid(at + ".id", "must be 1 to 40 letters, digits, hyphens or underscores"));
        }
        if (!ids.add(id)) {
          return Optional.of(new ComponentValidator.Invalid(at + ".id", "is used by another item"));
        }
        if (item.has("text") && item.get("text").stringValue().contains("\n")) {
          return Optional.of(new ComponentValidator.Invalid(at + ".text", "must be one line"));
        }
      }
    }
    return Optional.empty();
  }
}
