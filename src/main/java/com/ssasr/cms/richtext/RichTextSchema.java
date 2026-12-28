package com.ssasr.cms.richtext;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/**
 * The one list of what a section body may contain (Requirement 7.7). The validator, the text extractor and the
 * public-output code read it; nothing else decides what a node, mark or attribute is allowed to be. To add a node
 * type later (a formula, a molecule drawing), add one entry to {@link #NODES} here, and the same type to the
 * editor in {@code ssasr-unified/src/admin/editor} and to the renderer.
 *
 * <p>The attribute rules come from what the TipTap editor really writes (checked against
 * {@code src/test/resources/richtext/editor-output.json}): besides the attributes that matter, it always adds a few
 * that are {@code null}: {@code title} on a link, {@code type} on an ordered list, {@code colwidth} and
 * {@code align} on a table cell. Those are accepted only as {@code null} and are left out of the stored form, so a
 * real value is still refused.
 */
public final class RichTextSchema {

  public static final String DOC = "doc";
  public static final String PARAGRAPH = "paragraph";
  public static final String HEADING = "heading";
  public static final String BULLET_LIST = "bulletList";
  public static final String ORDERED_LIST = "orderedList";
  public static final String LIST_ITEM = "listItem";
  public static final String BLOCKQUOTE = "blockquote";
  public static final String HORIZONTAL_RULE = "horizontalRule";
  public static final String HARD_BREAK = "hardBreak";
  public static final String TABLE = "table";
  public static final String TABLE_ROW = "tableRow";
  public static final String TABLE_HEADER = "tableHeader";
  public static final String TABLE_CELL = "tableCell";
  public static final String IMAGE = "image";
  public static final String TEXT = "text";

  public static final String BOLD = "bold";
  public static final String ITALIC = "italic";
  public static final String UNDERLINE = "underline";
  public static final String LINK = "link";

  /** Headings are level 3 and 4: the section heading is level 2 and the page title is level 1. */
  public static final int MIN_HEADING_LEVEL = 3;
  public static final int MAX_HEADING_LEVEL = 4;
  public static final int MAX_SPAN = 20;

  /** Checks one attribute value. Returns a short message, or null when the value is fine. */
  @FunctionalInterface
  public interface ValueCheck {
    String problem(JsonNode value);
  }

  /**
   * One attribute. {@code required}: it must be present and not null. Otherwise a missing value or a JSON null
   * means "not set" and is left out of the stored form.
   */
  public record AttrSpec(String name, boolean required, ValueCheck check) {}

  /**
   * One node type. {@code children}: the node types that may be inside it (empty for a leaf).
   * {@code marks}: for the text node, the marks it may carry.
   */
  public record NodeSpec(String type, Map<String, AttrSpec> attrs, Set<String> children, Set<String> marks) {
    public boolean isText() {
      return TEXT.equals(type);
    }

    public boolean isLeaf() {
      return children.isEmpty() && !isText();
    }
  }

  /** One mark type and its attributes. */
  public record MarkSpec(String type, Map<String, AttrSpec> attrs) {}

  /** Every node type, by name. Keep the order: the first is the root. */
  public static final Map<String, NodeSpec> NODES;

  /** Every mark type, by name. */
  public static final Map<String, MarkSpec> MARKS;

  static {
    Set<String> blocks = Set.of(PARAGRAPH, HEADING, BULLET_LIST, ORDERED_LIST, BLOCKQUOTE, HORIZONTAL_RULE, TABLE);
    // Quotes and table cells may hold paragraphs and lists, which is what TipTap lets an editor put there.
    Set<String> paragraphsAndLists = Set.of(PARAGRAPH, BULLET_LIST, ORDERED_LIST);

    Map<String, AttrSpec> noAttrs = Map.of();
    Map<String, AttrSpec> cellAttrs = attrs(
        optional("colspan", Checks.integerBetween(1, MAX_SPAN)),
        optional("rowspan", Checks.integerBetween(1, MAX_SPAN)),
        optional("colwidth", Checks.mustBeNull()),
        optional("align", Checks.mustBeNull()));

    Map<String, NodeSpec> nodes = new LinkedHashMap<>();
    add(nodes, new NodeSpec(DOC, noAttrs, blocks, Set.of()));
    add(nodes, new NodeSpec(PARAGRAPH, noAttrs, Set.of(TEXT, HARD_BREAK, IMAGE), Set.of()));
    add(nodes, new NodeSpec(HEADING, attrs(required("level", Checks.integerBetween(MIN_HEADING_LEVEL, MAX_HEADING_LEVEL))),
        Set.of(TEXT, HARD_BREAK), Set.of()));
    add(nodes, new NodeSpec(BULLET_LIST, noAttrs, Set.of(LIST_ITEM), Set.of()));
    add(nodes, new NodeSpec(ORDERED_LIST, attrs(
        optional("start", Checks.integerBetween(1, 99_999)),
        optional("type", Checks.mustBeNull())), Set.of(LIST_ITEM), Set.of()));
    add(nodes, new NodeSpec(LIST_ITEM, noAttrs, paragraphsAndLists, Set.of()));
    add(nodes, new NodeSpec(BLOCKQUOTE, noAttrs, paragraphsAndLists, Set.of()));
    add(nodes, new NodeSpec(HORIZONTAL_RULE, noAttrs, Set.of(), Set.of()));
    add(nodes, new NodeSpec(HARD_BREAK, noAttrs, Set.of(), Set.of()));
    add(nodes, new NodeSpec(TABLE, noAttrs, Set.of(TABLE_ROW), Set.of()));
    add(nodes, new NodeSpec(TABLE_ROW, noAttrs, Set.of(TABLE_HEADER, TABLE_CELL), Set.of()));
    add(nodes, new NodeSpec(TABLE_HEADER, cellAttrs, paragraphsAndLists, Set.of()));
    add(nodes, new NodeSpec(TABLE_CELL, cellAttrs, paragraphsAndLists, Set.of()));
    // An image carries only the id of a Media record. A free URL is not an attribute, so it is refused.
    add(nodes, new NodeSpec(IMAGE, attrs(required("mediaId", Checks.mediaId())), Set.of(), Set.of()));
    add(nodes, new NodeSpec(TEXT, noAttrs, Set.of(), Set.of(BOLD, ITALIC, UNDERLINE, LINK)));
    NODES = Map.copyOf(nodes);

    Map<String, MarkSpec> marks = new LinkedHashMap<>();
    marks.put(BOLD, new MarkSpec(BOLD, noAttrs));
    marks.put(ITALIC, new MarkSpec(ITALIC, noAttrs));
    marks.put(UNDERLINE, new MarkSpec(UNDERLINE, noAttrs));
    // A link has only an address and a title. target, rel and class are not allowed: the renderer sets rel itself.
    marks.put(LINK, new MarkSpec(LINK, attrs(required("href", Checks.link()), optional("title", Checks.shortText(300)))));
    MARKS = Map.copyOf(marks);
  }

  private RichTextSchema() {}

  public static NodeSpec node(String type) {
    return NODES.get(type);
  }

  public static MarkSpec mark(String type) {
    return MARKS.get(type);
  }

  private static void add(Map<String, NodeSpec> nodes, NodeSpec spec) {
    nodes.put(spec.type(), spec);
  }

  private static AttrSpec required(String name, ValueCheck check) {
    return new AttrSpec(name, true, check);
  }

  private static AttrSpec optional(String name, ValueCheck check) {
    return new AttrSpec(name, false, check);
  }

  private static Map<String, AttrSpec> attrs(AttrSpec... specs) {
    Map<String, AttrSpec> map = new LinkedHashMap<>();
    for (AttrSpec spec : specs) {
      map.put(spec.name(), spec);
    }
    return Map.copyOf(map);
  }

  /** The value checks the schema uses. */
  static final class Checks {

    private Checks() {}

    /** A whole number between {@code min} and {@code max}. A string, a decimal or a huge number is refused. */
    static ValueCheck integerBetween(int min, int max) {
      return value -> {
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
          return "must be a whole number";
        }
        int v = value.intValue();
        return v < min || v > max ? "must be between " + min + " and " + max : null;
      };
    }

    /** The id of a Media record. That the record exists is checked by the validator, which is given the existing ids. */
    static ValueCheck mediaId() {
      return value -> {
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 1) {
          return "must be the id of an uploaded image";
        }
        return null;
      };
    }

    /** Accepts only a JSON null: the editor writes some attributes with no value, and a real value is not allowed. */
    static ValueCheck mustBeNull() {
      return value -> value.isNull() ? null : "is not allowed";
    }

    static ValueCheck shortText(int maxLength) {
      return value -> {
        if (!value.isString()) {
          return "must be text";
        }
        String s = value.stringValue();
        if (s.length() > maxLength) {
          return "must be at most " + maxLength + " characters";
        }
        return s.chars().anyMatch(c -> Character.isISOControl(c)) ? "must not contain control characters" : null;
      };
    }

    static ValueCheck link() {
      return value -> {
        if (!value.isString()) {
          return "must be text";
        }
        return LinkTargets.problem(value.stringValue());
      };
    }
  }
}
