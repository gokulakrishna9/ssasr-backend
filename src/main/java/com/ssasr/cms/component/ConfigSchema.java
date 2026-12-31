package com.ssasr.cms.component;

import com.ssasr.cms.media.MediaKind;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/**
 * The closed vocabulary a component type uses to describe its configuration (layout spec, design "Component
 * sections"). {@link ComponentValidator} walks a configuration against it; nothing outside the schema is accepted.
 */
public final class ConfigSchema {
  private ConfigSchema() {}

  /** One field spec. */
  public sealed interface Spec permits Text, IntegerSpec, Bool, OneOf, IsoDate, Link, MediaRef, ObjectSpec, ListSpec, Cells, Variant {}

  /**
   * A string without control characters (line breaks are allowed), at most {@code max} characters. {@code shown}
   * marks text a Visitor reads; it goes to the claim check. Set it with {@link #visible()}.
   */
  public record Text(int max, boolean shown) implements Spec {
    public Text visible() {
      return new Text(max, true);
    }
  }

  public record IntegerSpec(long min, long max) implements Spec {}

  public record Bool() implements Spec {}

  public record OneOf(Set<String> values) implements Spec {}

  /** {@code YYYY-MM-DD}, a real date. */
  public record IsoDate() implements Spec {}

  /** An address by the rich-text link rule: {@code https}, {@code http}, {@code mailto}, {@code tel} or {@code /path}. */
  public record Link() implements Spec {}

  /** What a component does with a media item a Visitor may not see (missing, or its copyright not cleared). */
  public enum OnMissing {
    /** Leave out the list item that holds it. */
    DROP_ITEM,
    /** Keep the field as null; the website shows the missing-file notice. */
    NULL
  }

  /** A media id (a positive integer) of the given kind. */
  public record MediaRef(MediaKind kind, OnMissing onMissing) implements Spec {}

  /** A field of an object. */
  public record Field(String name, Spec spec, boolean required) {}

  /** An object with exactly these fields, in this order; any other field is refused. */
  public record ObjectSpec(Map<String, Field> fields) implements Spec {}

  public record ListSpec(Spec item, int min, int max) implements Spec {}

  /**
   * A list of plain values (string, number, boolean or null), for tables. {@code shown} marks the strings as text a
   * Visitor reads; they go to the claim check. Set it with {@link #visible()}.
   */
  public record Cells(int maxItems, int maxText, boolean shown) implements Spec {
    public Cells visible() {
      return new Cells(maxItems, maxText, true);
    }
  }

  /**
   * An object that is one of several kinds, named by the text field {@code field} (for example {@code kind: "TEXT"}).
   * Each case is a whole object spec whose first field is {@code field} with its one allowed name; build it with
   * {@link #variant}.
   */
  public record Variant(String field, Map<String, ObjectSpec> cases) implements Spec {
    /** The case a value names, or null when it names none. */
    public ObjectSpec caseOf(JsonNode node) {
      if (node == null || !node.isObject()) {
        return null;
      }
      JsonNode name = node.get(field);
      return name != null && name.isString() ? cases.get(name.stringValue()) : null;
    }
  }

  /** One case of a {@link Variant}: its name and its fields (without the naming field). */
  public record Case(String name, Field[] fields) {}

  public static Case when(String name, Field... fields) {
    return new Case(name, fields);
  }

  public static Variant variant(String field, Case... cases) {
    Map<String, ObjectSpec> byName = new LinkedHashMap<>();
    for (Case c : cases) {
      Field[] all = new Field[c.fields().length + 1];
      all[0] = required(field, oneOf(c.name()));
      System.arraycopy(c.fields(), 0, all, 1, c.fields().length);
      if (byName.put(c.name(), object(all)) != null) {
        throw new IllegalArgumentException("Case named twice: " + c.name());
      }
    }
    return new Variant(field, java.util.Collections.unmodifiableMap(byName));
  }

  // ---- factories, so a type reads like its schema ----

  public static Text text(int max) {
    return new Text(max, false);
  }

  public static IntegerSpec integer(long min, long max) {
    return new IntegerSpec(min, max);
  }

  public static Bool bool() {
    return new Bool();
  }

  public static OneOf oneOf(String... values) {
    return new OneOf(new LinkedHashSet<>(Arrays.asList(values)));
  }

  public static <E extends Enum<E>> OneOf oneOf(Class<E> type) {
    return oneOf(Arrays.stream(type.getEnumConstants()).map(Enum::name).toArray(String[]::new));
  }

  public static IsoDate isoDate() {
    return new IsoDate();
  }

  public static Link link() {
    return new Link();
  }

  public static MediaRef media(MediaKind kind, OnMissing onMissing) {
    return new MediaRef(kind, onMissing);
  }

  public static Field required(String name, Spec spec) {
    return new Field(name, spec, true);
  }

  public static Field optional(String name, Spec spec) {
    return new Field(name, spec, false);
  }

  public static ObjectSpec object(Field... fields) {
    Map<String, Field> byName = new LinkedHashMap<>();
    for (Field f : fields) {
      if (byName.put(f.name(), f) != null) {
        throw new IllegalArgumentException("Field named twice: " + f.name());
      }
    }
    return new ObjectSpec(java.util.Collections.unmodifiableMap(byName));
  }

  public static ListSpec list(Spec item, int min, int max) {
    if (min < 0 || max < min) {
      throw new IllegalArgumentException("list bounds " + min + ".." + max);
    }
    return new ListSpec(item, min, max);
  }

  public static Cells cells(int maxItems, int maxText) {
    return new Cells(maxItems, maxText, false);
  }

  /** The names of a OneOf, for messages. */
  static String names(OneOf spec) {
    return String.join(", ", List.copyOf(spec.values()));
  }
}
