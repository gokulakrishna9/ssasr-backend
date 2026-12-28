package com.ssasr.cms.richtext;

import java.util.Set;
import tools.jackson.databind.JsonNode;

/**
 * The plain text of a section body, for the claim check. Text inside one block runs together (so a word split by
 * a bold mark, {@code pa<b>tent</b>}, is one word); blocks and cells are separated by a blank line (a hard break is one line break), so the end of
 * one paragraph and the start of the next never form a phrase. Images and attributes contribute nothing.
 *
 * <p>Lenient on purpose: it reads whatever {@code text} it finds and never throws, because it also runs on bodies
 * that were stored before a rule changed. Depth is capped.
 */
public final class TextExtractor {

  private static final int MAX_DEPTH = 64;
  private static final int MAX_LENGTH = 1_000_000;

  /** Nodes whose end starts a new line in the extracted text. */
  private static final Set<String> BREAKS_AFTER = Set.of(
      RichTextSchema.PARAGRAPH, RichTextSchema.HEADING, RichTextSchema.LIST_ITEM, RichTextSchema.BLOCKQUOTE,
      RichTextSchema.TABLE_ROW, RichTextSchema.TABLE_CELL, RichTextSchema.TABLE_HEADER, RichTextSchema.HORIZONTAL_RULE);

  private TextExtractor() {}

  public static String extract(JsonNode document) {
    StringBuilder out = new StringBuilder();
    if (document != null) {
      walk(document, out, 0);
    }
    return out.toString();
  }

  private static void walk(JsonNode node, StringBuilder out, int depth) {
    if (depth > MAX_DEPTH || out.length() > MAX_LENGTH || node == null || !node.isObject()) {
      return;
    }
    JsonNode type = node.get("type");
    String typeName = type != null && type.isString() ? type.stringValue() : "";
    if (RichTextSchema.TEXT.equals(typeName)) {
      JsonNode text = node.get("text");
      if (text != null && text.isString()) {
        out.append(text.stringValue());
      }
      return;
    }
    if (RichTextSchema.HARD_BREAK.equals(typeName)) {
      out.append('\n');
      return;
    }
    JsonNode content = node.get("content");
    if (content != null && content.isArray()) {
      for (JsonNode child : content) {
        walk(child, out, depth + 1);
      }
    }
    if (BREAKS_AFTER.contains(typeName)) {
      out.append("\n\n");
    }
  }
}
