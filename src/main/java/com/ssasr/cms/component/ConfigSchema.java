package com.ssasr.cms.component;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The closed vocabulary a component type uses to describe its configuration (layout spec, design "Component
 * sections"). {@link ComponentValidator} walks a configuration against it; nothing outside the schema is accepted.
 */
public final class ConfigSchema {
  private ConfigSchema() {}

  /** One field spec. */
  public sealed interface Spec permits Text, IntegerSpec, Bool, OneOf, IsoDate, Link, MediaRef, ObjectSpec, ListSpec, Cells {}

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

  /** A list of plain values (string, number, boolean or null), for tables. */
  public record Cells(int maxItems, int maxText) implements Spec {}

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
    return new Cells(maxItems, maxText);
  }

  /** The names of a OneOf, for messages. */
  static String names(OneOf spec) {
    return String.join(", ", List.copyOf(spec.values()));
  }
}
