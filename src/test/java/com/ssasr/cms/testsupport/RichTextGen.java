package com.ssasr.cms.testsupport;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Random section bodies for property tests. {@link #validDocument} builds only from the allowed vocabulary, so
 * it is valid by construction. It also uses the shapes the real editor writes (null attributes, empty
 * {@code attrs}, empty {@code content}), which the validator accepts and cleans.
 */
public final class RichTextGen {

  private static final JsonNodeFactory F = JsonNodeFactory.instance;

  /** Link addresses that are allowed. */
  public static final List<String> GOOD_HREFS = List.of(
      "https://example.org", "https://example.org/a/b?c=d#e", "http://example.org", "mailto:info@ssasr.org",
      "tel:+918762261769", "/", "/about", "/biophoton/about/history", "HTTPS://EXAMPLE.ORG/Up");

  private static final String[] ALPHABET = {
      "a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z",
      "A", "B", "C", "Z", "0", "1", "2", "9", " ", " ", " ", ".", ",", ";", ":", "!", "?", "'", "\"", "-", "_", "(", ")", "[", "]",
      "{", "}", "<", ">", "&", "%", "$", "#", "@", "/", "\\", "\u00e9", "\u00fc", "\u0c24", "\u0c46", "\u2013", "\uD83D\uDE00", "\uD83C\uDF3F"};

  private RichTextGen() {}

  public static ObjectNode validDocument(Random r, List<Long> mediaIds) {
    return new Builder(r, mediaIds).document();
  }

  /** A string of 1 to {@code maxLength} characters from the alphabet above. Never empty. */
  public static String text(Random r, int maxLength) {
    int length = 1 + r.nextInt(maxLength);
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < length; i++) {
      sb.append(ALPHABET[r.nextInt(ALPHABET.length)]);
    }
    return sb.toString();
  }

  // ---------------------------------------------------------------------------------------------------------------

  private static final class Builder {

    private final Random r;
    private final List<Long> media;

    Builder(Random r, List<Long> media) {
      this.r = r;
      this.media = media;
    }

    private ObjectNode node(String type) {
      return F.objectNode().put("type", type);
    }

    private boolean chance(int percent) {
      return r.nextInt(100) < percent;
    }

    ObjectNode document() {
      ObjectNode doc = node("doc");
      int blocks = 1 + r.nextInt(6);
      ArrayNode content = doc.putArray("content");
      for (int i = 0; i < blocks; i++) {
        content.add(block(2));
      }
      return doc;
    }

    private ObjectNode block(int listBudget) {
      int pick = r.nextInt(100);
      if (pick < 35) return paragraph();
      if (pick < 50) return heading();
      if (pick < 60) return list(false, listBudget);
      if (pick < 70) return list(true, listBudget);
      if (pick < 78) return blockquote();
      if (pick < 83) return node("horizontalRule");
      return table();
    }

    private ObjectNode paragraph() {
      ObjectNode p = node("paragraph");
      if (chance(5)) p.putObject("attrs");
      if (chance(3)) p.putNull("attrs");
      inline(p, true);
      return p;
    }

    private ObjectNode heading() {
      ObjectNode h = node("heading");
      h.putObject("attrs").put("level", 3 + r.nextInt(2));
      inline(h, false);
      return h;
    }

    /** Adds 0 to 4 inline nodes as {@code content}. */
    private void inline(ObjectNode parent, boolean allowImage) {
      int count = chance(10) ? 0 : 1 + r.nextInt(4);
      if (count == 0) {
        if (chance(30)) parent.putArray("content");
        return;
      }
      ArrayNode content = parent.putArray("content");
      for (int i = 0; i < count; i++) {
        int pick = r.nextInt(100);
        if (pick < 70 || (pick >= 80 && !(allowImage && !media.isEmpty()))) {
          content.add(textNode());
        } else if (pick < 80) {
          content.add(node("hardBreak"));
        } else {
          content.add(node("image").<ObjectNode>set("attrs", F.objectNode().put("mediaId", media.get(r.nextInt(media.size())))));
        }
      }
    }

    private ObjectNode textNode() {
      ObjectNode t = node("text");
      ArrayNode marks = F.arrayNode();
      List<String> simple = new ArrayList<>(List.of("bold", "italic", "underline"));
      java.util.Collections.shuffle(simple, r);
      for (String m : simple) {
        if (chance(25)) marks.add(node(m));
      }
      if (chance(25)) {
        ObjectNode link = node("link");
        ObjectNode attrs = link.putObject("attrs");
        attrs.put("href", GOOD_HREFS.get(r.nextInt(GOOD_HREFS.size())));
        int title = r.nextInt(10);
        if (title < 3) attrs.put("title", text(r, 20).replaceAll("[\\p{Cntrl}]", " "));
        else if (title < 4) attrs.putNull("title");
        marks.add(link);
      }
      if (!marks.isEmpty() || chance(3)) t.set("marks", marks);
      t.put("text", text(r, 24));
      return t;
    }

    private ObjectNode list(boolean ordered, int listBudget) {
      ObjectNode l = node(ordered ? "orderedList" : "bulletList");
      if (ordered && chance(50)) {
        ObjectNode a = l.putObject("attrs");
        a.put("start", 1 + r.nextInt(99_999));
        if (chance(50)) a.putNull("type");
      }
      ArrayNode items = l.putArray("content");
      int count = 1 + r.nextInt(3);
      for (int i = 0; i < count; i++) {
        ObjectNode item = node("listItem");
        ArrayNode content = item.putArray("content");
        content.add(paragraph());
        if (listBudget > 0 && chance(25)) {
          content.add(list(chance(50), listBudget - 1));
        }
        items.add(item);
      }
      return l;
    }

    private ObjectNode blockquote() {
      ObjectNode q = node("blockquote");
      ArrayNode content = q.putArray("content");
      int count = 1 + r.nextInt(2);
      for (int i = 0; i < count; i++) {
        content.add(chance(80) ? paragraph() : list(chance(50), 0));
      }
      return q;
    }

    private ObjectNode table() {
      ObjectNode t = node("table");
      ArrayNode rows = t.putArray("content");
      int rowCount = 1 + r.nextInt(3);
      int cols = 1 + r.nextInt(3);
      for (int i = 0; i < rowCount; i++) {
        ObjectNode row = node("tableRow");
        ArrayNode cells = row.putArray("content");
        for (int j = 0; j < cols; j++) {
          ObjectNode cell = node(i == 0 && chance(60) ? "tableHeader" : "tableCell");
          if (chance(60)) {
            ObjectNode a = cell.putObject("attrs");
            if (chance(70)) a.put("colspan", 1 + r.nextInt(20));
            if (chance(70)) a.put("rowspan", 1 + r.nextInt(20));
            if (chance(50)) a.putNull("colwidth");
            if (chance(50)) a.putNull("align");
          }
          ArrayNode content = cell.putArray("content");
          int paragraphs = 1 + r.nextInt(2);
          for (int k = 0; k < paragraphs; k++) {
            content.add(chance(85) ? paragraph() : list(chance(50), 0));
          }
          cells.add(cell);
        }
        rows.add(row);
      }
      return t;
    }
  }

  // ---------------------------------------------------------------------------------------------------------------

  /** Any JSON at all, with a bias towards things that look like nodes, attributes and marks. */
  public static JsonNode anyJson(Random r, int depth) {
    return new Wild(r).value(depth);
  }

  private static final class Wild {

    private static final String[] TYPES = {
        "doc", "paragraph", "heading", "bulletList", "orderedList", "listItem", "blockquote", "horizontalRule", "hardBreak",
        "table", "tableRow", "tableHeader", "tableCell", "image", "text", "codeBlock", "script", "", "TEXT", "bold", "link"};
    private static final String[] KEYS = {
        "type", "content", "attrs", "marks", "text", "level", "href", "title", "mediaId", "start", "colspan", "rowspan",
        "src", "onclick", "style", "__proto__", "a/b", "~", ""};
    private static final String[] STRINGS = {
        "", " ", "x", "javascript:alert(1)", "https://example.org", "/a", "//evil", "3", "null", "true", "\u0000", "\uD83D\uDE00",
        "line\nbreak", "<script>", "a".repeat(5_000)};

    private final Random r;

    Wild(Random r) {
      this.r = r;
    }

    private <T> T pick(T[] values) {
      return values[r.nextInt(values.length)];
    }

    JsonNode scalar() {
      return switch (r.nextInt(8)) {
        case 0 -> F.nullNode();
        case 1 -> F.booleanNode(r.nextBoolean());
        case 2 -> F.numberNode(r.nextInt(30) - 5);
        case 3 -> F.numberNode(Long.MAX_VALUE - r.nextInt(3));
        case 4 -> F.numberNode(r.nextDouble() * 10);
        case 5 -> F.numberNode(new java.math.BigInteger("9223372036854775808").add(java.math.BigInteger.valueOf(r.nextInt(5))));
        default -> F.stringNode(pick(STRINGS));
      };
    }

    JsonNode value(int depth) {
      if (depth <= 0) {
        return scalar();
      }
      return switch (r.nextInt(10)) {
        case 0, 1 -> scalar();
        case 2 -> array(depth);
        case 3 -> object(depth);
        default -> nodeShaped(depth);
      };
    }

    private ArrayNode array(int depth) {
      ArrayNode a = F.arrayNode();
      int n = r.nextInt(4);
      for (int i = 0; i < n; i++) a.add(value(depth - 1));
      return a;
    }

    private ObjectNode object(int depth) {
      ObjectNode o = F.objectNode();
      int n = r.nextInt(4);
      for (int i = 0; i < n; i++) o.set(pick(KEYS), value(depth - 1));
      return o;
    }

    private ObjectNode nodeShaped(int depth) {
      ObjectNode n = F.objectNode();
      n.set("type", r.nextInt(12) == 0 ? scalar() : F.stringNode(pick(TYPES)));
      if (r.nextInt(100) < 60) n.set("content", r.nextInt(8) == 0 ? value(depth - 1) : nodes(depth - 1));
      if (r.nextInt(100) < 40) n.set("attrs", r.nextInt(8) == 0 ? value(depth - 1) : object(depth - 1));
      if (r.nextInt(100) < 25) n.set("marks", r.nextInt(8) == 0 ? value(depth - 1) : marks(depth - 1));
      if (r.nextInt(100) < 30) n.set("text", r.nextInt(5) == 0 ? value(depth - 1) : F.stringNode(pick(STRINGS)));
      if (r.nextInt(100) < 5) n.set(pick(KEYS), value(depth - 1));
      return n;
    }

    private ArrayNode nodes(int depth) {
      ArrayNode a = F.arrayNode();
      int n = r.nextInt(4);
      for (int i = 0; i < n; i++) a.add(nodeShaped(depth));
      return a;
    }

    private ArrayNode marks(int depth) {
      ArrayNode a = F.arrayNode();
      int n = r.nextInt(3);
      for (int i = 0; i < n; i++) {
        ObjectNode m = F.objectNode();
        m.set("type", F.stringNode(pick(new String[] {"bold", "italic", "underline", "link", "code", "strike", ""})));
        if (r.nextBoolean()) m.set("attrs", object(depth - 1));
        a.add(m);
      }
      return a;
    }
  }

  /**
   * Replaces one random value somewhere in the tree (an array element or an object field) with random JSON,
   * or removes it. Used to damage a valid document in a way nobody planned.
   */
  public static void corrupt(JsonNode root, Random r) {
    List<Runnable> edits = new ArrayList<>();
    collect(root, r, edits);
    if (!edits.isEmpty()) {
      edits.get(r.nextInt(edits.size())).run();
    }
  }

  private static void collect(JsonNode node, Random r, List<Runnable> edits) {
    if (node instanceof ObjectNode object) {
      for (String key : List.copyOf(object.propertyNames().stream().toList())) {
        edits.add(() -> object.set(key, anyJson(r, 2)));
        edits.add(() -> object.remove(key));
        collect(object.get(key), r, edits);
      }
    } else if (node instanceof ArrayNode array) {
      for (int i = 0; i < array.size(); i++) {
        int index = i;
        edits.add(() -> array.set(index, anyJson(r, 2)));
        edits.add(() -> array.remove(index));
        collect(array.get(i), r, edits);
      }
    }
  }
}
