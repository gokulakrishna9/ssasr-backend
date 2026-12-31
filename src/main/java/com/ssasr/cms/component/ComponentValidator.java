package com.ssasr.cms.component;

import com.ssasr.cms.media.MediaKind;
import com.ssasr.cms.richtext.LinkTargets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Checks a component configuration against its type's schema (layout spec, Requirement 11.3). Pure: the caller
 * passes the media that exist, with their kinds. The result has the shape of the rich-text validator's: either the
 * normalised configuration with the media it uses and the texts a Visitor reads, or the path of the first field that
 * is wrong (for example {@code slides[3].caption}) and a message.
 *
 * <p>Normalised means: fields in schema order, text without surrounding spaces, an optional field that is null or
 * empty text left out. Only the normalised JSON is stored (Requirement 11.5).
 */
public final class ComponentValidator {
  private ComponentValidator() {}

  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

  public sealed interface Result permits Valid, Invalid {}

  /** {@code config} is the normalised tree and {@code json} its text, as stored. */
  public record Valid(JsonNode config, String json, Set<Long> mediaIds, List<String> visibleTexts) implements Result {}

  /** {@code path} is empty for the configuration itself. */
  public record Invalid(String path, String message) implements Result {}

  private static final class Problem extends RuntimeException {
    final Invalid invalid;

    Problem(String path, String message) {
      super(message, null, false, false);
      this.invalid = new Invalid(path, message);
    }
  }

  private static final class Walk {
    final Map<Long, MediaKind> existing;
    final Set<Long> mediaIds = new LinkedHashSet<>();
    final List<String> texts = new ArrayList<>();

    Walk(Map<Long, MediaKind> existing) {
      this.existing = existing;
    }
  }

  /**
   * @param existing the media that exist among those the configuration refers to (see {@link #referencedMediaIds}),
   *                 with their kinds
   */
  public static Result validate(ComponentType type, JsonNode config, Map<Long, MediaKind> existing) {
    Walk walk = new Walk(existing);
    JsonNode normalised;
    try {
      normalised = value(type.schema(), config, "", walk);
    } catch (Problem p) {
      return p.invalid;
    }
    Optional<Invalid> rule = type.check(normalised);
    if (rule.isPresent()) {
      return rule.get();
    }
    return new Valid(normalised, MAPPER.writeValueAsString(normalised), Set.copyOf(walk.mediaIds), List.copyOf(walk.texts));
  }

  /**
   * The ids in the media fields of a configuration, found without validating it, so the caller can ask the database
   * which exist. Never throws.
   */
  public static Set<Long> referencedMediaIds(ComponentType type, JsonNode config) {
    Set<Long> ids = new HashSet<>();
    collect(type.schema(), config, ids, 0);
    return ids;
  }

  /** The texts a Visitor reads in a stored configuration, for the claim check. Never throws. */
  public static List<String> visibleTexts(ComponentType type, JsonNode config) {
    List<String> texts = new ArrayList<>();
    texts(type.schema(), config, texts, 0);
    return texts;
  }

  // ---- the walk ----

  private static JsonNode value(ConfigSchema.Spec spec, JsonNode node, String path, Walk walk) {
    if (node == null || node.isNull() || node.isMissingNode()) {
      throw new Problem(path, "is required");
    }
    return switch (spec) {
      case ConfigSchema.Text t -> text(t, node, path, walk);
      case ConfigSchema.IntegerSpec i -> {
        if (!node.isIntegralNumber() || !node.canConvertToLong()) {
          throw new Problem(path, "must be a whole number");
        }
        long v = node.longValue();
        if (v < i.min() || v > i.max()) {
          throw new Problem(path, "must be between " + i.min() + " and " + i.max());
        }
        yield MAPPER.getNodeFactory().numberNode(v);
      }
      case ConfigSchema.Bool b -> {
        if (!node.isBoolean()) {
          throw new Problem(path, "must be true or false");
        }
        yield MAPPER.getNodeFactory().booleanNode(node.booleanValue());
      }
      case ConfigSchema.OneOf o -> {
        if (!node.isString() || !o.values().contains(node.stringValue())) {
          throw new Problem(path, "must be one of " + ConfigSchema.names(o));
        }
        yield MAPPER.getNodeFactory().stringNode(node.stringValue());
      }
      case ConfigSchema.IsoDate d -> {
        if (!node.isString() || !DATE.matcher(node.stringValue()).matches()) {
          throw new Problem(path, "must be a date as YYYY-MM-DD");
        }
        try {
          LocalDate.parse(node.stringValue());
        } catch (DateTimeException e) {
          throw new Problem(path, "is not a real date");
        }
        yield MAPPER.getNodeFactory().stringNode(node.stringValue());
      }
      case ConfigSchema.Link l -> {
        if (!node.isString()) {
          throw new Problem(path, "must be an address");
        }
        String href = node.stringValue().strip();
        String problem = LinkTargets.problem(href);
        if (problem != null) {
          throw new Problem(path, problem);
        }
        yield MAPPER.getNodeFactory().stringNode(href);
      }
      case ConfigSchema.MediaRef m -> media(m, node, path, walk);
      case ConfigSchema.ObjectSpec o -> object(o, node, path, walk);
      case ConfigSchema.ListSpec l -> list(l, node, path, walk);
      case ConfigSchema.Cells c -> cells(c, node, path, walk);
      case ConfigSchema.Variant v -> {
        if (!node.isObject()) {
          throw new Problem(path, "must be an object");
        }
        ConfigSchema.ObjectSpec chosen = v.caseOf(node);
        if (chosen == null) {
          throw new Problem(join(path, v.field()), "must be one of " + String.join(", ", v.cases().keySet()));
        }
        yield object(chosen, node, path, walk);
      }
    };
  }

  private static JsonNode text(ConfigSchema.Text spec, JsonNode node, String path, Walk walk) {
    if (!node.isString()) {
      throw new Problem(path, "must be text");
    }
    String value = node.stringValue().strip();
    if (value.isEmpty()) {
      throw new Problem(path, "must not be empty");
    }
    if (value.codePointCount(0, value.length()) > spec.max()) {
      throw new Problem(path, "must be at most " + spec.max() + " characters");
    }
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (Character.isISOControl(c) && c != '\n') {
        throw new Problem(path, "must not contain control characters");
      }
    }
    if (spec.shown()) {
      walk.texts.add(value);
    }
    return MAPPER.getNodeFactory().stringNode(value);
  }

  private static JsonNode media(ConfigSchema.MediaRef spec, JsonNode node, String path, Walk walk) {
    if (!node.isIntegralNumber() || !node.canConvertToLong() || node.longValue() <= 0) {
      throw new Problem(path, "must be the id of a media file");
    }
    long id = node.longValue();
    MediaKind kind = walk.existing.get(id);
    if (kind == null) {
      throw new Problem(path, "names a media file that does not exist");
    }
    if (kind != spec.kind()) {
      throw new Problem(path, "must be " + article(spec.kind()));
    }
    walk.mediaIds.add(id);
    return MAPPER.getNodeFactory().numberNode(id);
  }

  private static String article(MediaKind kind) {
    return switch (kind) {
      case IMAGE -> "an image";
      case VIDEO -> "a video";
      case DOCUMENT -> "a document";
    };
  }

  private static JsonNode object(ConfigSchema.ObjectSpec spec, JsonNode node, String path, Walk walk) {
    if (!node.isObject()) {
      throw new Problem(path, "must be an object");
    }
    for (String name : node.propertyNames()) {
      if (!spec.fields().containsKey(name)) {
        throw new Problem(join(path, name), "is not a field of this component");
      }
    }
    ObjectNode out = MAPPER.createObjectNode();
    for (ConfigSchema.Field field : spec.fields().values()) {
      JsonNode child = node.get(field.name());
      // An empty form field arrives as blank text: for any field that means "not set".
      boolean absent = child == null || child.isNull() || (child.isString() && child.stringValue().isBlank());
      if (absent) {
        if (field.required()) {
          throw new Problem(join(path, field.name()), "is required");
        }
        continue;
      }
      out.set(field.name(), value(field.spec(), child, join(path, field.name()), walk));
    }
    return out;
  }

  private static JsonNode list(ConfigSchema.ListSpec spec, JsonNode node, String path, Walk walk) {
    if (!node.isArray()) {
      throw new Problem(path, "must be a list");
    }
    if (node.size() < spec.min() || node.size() > spec.max()) {
      throw new Problem(path, spec.min() == spec.max()
          ? "must have " + spec.min() + " items"
          : "must have " + spec.min() + " to " + spec.max() + " items");
    }
    ArrayNode out = MAPPER.createArrayNode();
    for (int i = 0; i < node.size(); i++) {
      out.add(value(spec.item(), node.get(i), path + "[" + i + "]", walk));
    }
    return out;
  }

  private static JsonNode cells(ConfigSchema.Cells spec, JsonNode node, String path, Walk walk) {
    if (!node.isArray()) {
      throw new Problem(path, "must be a list");
    }
    if (node.size() > spec.maxItems()) {
      throw new Problem(path, "must have at most " + spec.maxItems() + " items");
    }
    ArrayNode out = MAPPER.createArrayNode();
    for (int i = 0; i < node.size(); i++) {
      JsonNode cell = node.get(i);
      String at = path + "[" + i + "]";
      if (cell.isNull() || cell.isBoolean() || cell.isNumber()) {
        out.add(cell.deepCopy());
      } else if (cell.isString()) {
        String v = cell.stringValue();
        if (v.codePointCount(0, v.length()) > spec.maxText()) {
          throw new Problem(at, "must be at most " + spec.maxText() + " characters");
        }
        if (spec.shown() && !v.isBlank()) {
          walk.texts.add(v);
        }
        out.add(v);
      } else {
        throw new Problem(at, "must be text, a number, true, false or empty");
      }
    }
    return out;
  }

  private static String join(String path, String name) {
    return path.isEmpty() ? name : path + "." + name;
  }

  // ---- lenient walks over stored or unchecked configurations ----

  private static final int MAX_DEPTH = 32;

  private static void collect(ConfigSchema.Spec spec, JsonNode node, Set<Long> ids, int depth) {
    if (node == null || depth > MAX_DEPTH) {
      return;
    }
    switch (spec) {
      case ConfigSchema.MediaRef m -> {
        if (node.isIntegralNumber() && node.canConvertToLong() && node.longValue() > 0) {
          ids.add(node.longValue());
        }
      }
      case ConfigSchema.ObjectSpec o -> {
        if (node.isObject()) {
          o.fields().values().forEach(f -> collect(f.spec(), node.get(f.name()), ids, depth + 1));
        }
      }
      case ConfigSchema.ListSpec l -> {
        if (node.isArray()) {
          for (int i = 0; i < Math.min(node.size(), l.max()); i++) {
            collect(l.item(), node.get(i), ids, depth + 1);
          }
        }
      }
      case ConfigSchema.Variant v -> {
        ConfigSchema.ObjectSpec chosen = v.caseOf(node);
        if (chosen != null) {
          collect(chosen, node, ids, depth + 1);
        }
      }
      default -> {}
    }
  }

  private static void texts(ConfigSchema.Spec spec, JsonNode node, List<String> out, int depth) {
    if (node == null || depth > MAX_DEPTH) {
      return;
    }
    switch (spec) {
      case ConfigSchema.Text t -> {
        if (t.shown() && node.isString() && !node.stringValue().isBlank()) {
          out.add(node.stringValue());
        }
      }
      case ConfigSchema.ObjectSpec o -> {
        if (node.isObject()) {
          o.fields().values().forEach(f -> texts(f.spec(), node.get(f.name()), out, depth + 1));
        }
      }
      case ConfigSchema.ListSpec l -> {
        if (node.isArray()) {
          node.forEach(item -> texts(l.item(), item, out, depth + 1));
        }
      }
      case ConfigSchema.Cells c -> {
        if (c.shown() && node.isArray()) {
          node.forEach(cell -> {
            if (cell.isString() && !cell.stringValue().isBlank()) {
              out.add(cell.stringValue());
            }
          });
        }
      }
      case ConfigSchema.Variant v -> {
        ConfigSchema.ObjectSpec chosen = v.caseOf(node);
        if (chosen != null) {
          texts(chosen, node, out, depth + 1);
        }
      }
      default -> {}
    }
  }
}
