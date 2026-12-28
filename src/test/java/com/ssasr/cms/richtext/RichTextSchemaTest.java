package com.ssasr.cms.richtext;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** The allow-list itself: it must say what Requirement 7.2 says, and agree with itself. */
class RichTextSchemaTest {

  @Test
  void theNodeTypesAreExactlyTheOnesOfRequirement72PlusTheRoot() {
    assertThat(RichTextSchema.NODES.keySet()).containsExactlyInAnyOrder(
        "doc", "paragraph", "heading", "bulletList", "orderedList", "listItem", "blockquote", "horizontalRule",
        "hardBreak", "table", "tableRow", "tableHeader", "tableCell", "image", "text");
  }

  @Test
  void theMarksAreExactlyTheOnesOfRequirement72() {
    assertThat(RichTextSchema.MARKS.keySet()).containsExactlyInAnyOrder("bold", "italic", "underline", "link");
  }

  @Test
  void nothingThatCouldCarryActiveContentIsAllowed() {
    assertThat(RichTextSchema.NODES.keySet()).doesNotContain("codeBlock", "html", "script", "iframe", "embed", "details", "taskList");
    assertThat(RichTextSchema.MARKS.keySet()).doesNotContain("code", "strike", "highlight", "textStyle", "subscript", "superscript");
  }

  @Test
  void everyChildTypeIsARegisteredNodeAndNoNodeMayHoldTheRoot() {
    RichTextSchema.NODES.values().forEach(spec ->
        assertThat(RichTextSchema.NODES.keySet()).as("children of %s", spec.type()).containsAll(spec.children()));
    RichTextSchema.NODES.values().forEach(spec -> assertThat(spec.children()).doesNotContain("doc"));
  }

  @Test
  void leavesAndTextHaveNoChildren() {
    for (String leaf : Set.of("horizontalRule", "hardBreak", "image", "text")) {
      assertThat(RichTextSchema.node(leaf).children()).as(leaf).isEmpty();
    }
    assertThat(RichTextSchema.node("image").isLeaf()).isTrue();
    assertThat(RichTextSchema.node("text").isText()).isTrue();
    assertThat(RichTextSchema.node("text").isLeaf()).isFalse();
  }

  @Test
  void onlyTextCarriesMarksAndAllMarksAreRegistered() {
    RichTextSchema.NODES.values().stream().filter(s -> !s.isText()).forEach(s -> assertThat(s.marks()).as(s.type()).isEmpty());
    assertThat(RichTextSchema.node("text").marks()).containsExactlyInAnyOrderElementsOf(RichTextSchema.MARKS.keySet());
  }

  @Test
  void theRootHoldsBlocksOnlyAndInlineContentSitsInsideBlocks() {
    assertThat(RichTextSchema.node("doc").children())
        .containsExactlyInAnyOrder("paragraph", "heading", "bulletList", "orderedList", "blockquote", "horizontalRule", "table");
    assertThat(RichTextSchema.node("paragraph").children()).containsExactlyInAnyOrder("text", "hardBreak", "image");
    assertThat(RichTextSchema.node("heading").children()).containsExactlyInAnyOrder("text", "hardBreak");
  }

  @Test
  void theOnlyAttributesAreTheOnesTheDesignAndTheEditorNeed() {
    assertThat(RichTextSchema.node("heading").attrs().keySet()).containsExactly("level");
    assertThat(RichTextSchema.node("image").attrs().keySet()).containsExactly("mediaId");
    assertThat(RichTextSchema.node("orderedList").attrs().keySet()).containsExactlyInAnyOrder("start", "type");
    assertThat(RichTextSchema.node("tableCell").attrs().keySet()).containsExactlyInAnyOrder("colspan", "rowspan", "colwidth", "align");
    assertThat(RichTextSchema.node("tableHeader").attrs()).isEqualTo(RichTextSchema.node("tableCell").attrs());
    assertThat(RichTextSchema.mark("link").attrs().keySet()).containsExactlyInAnyOrder("href", "title");
    for (String type : Set.of("paragraph", "bulletList", "listItem", "blockquote", "horizontalRule", "hardBreak", "table", "tableRow", "text")) {
      assertThat(RichTextSchema.node(type).attrs()).as(type).isEmpty();
    }
    for (String mark : Set.of("bold", "italic", "underline")) {
      assertThat(RichTextSchema.mark(mark).attrs()).as(mark).isEmpty();
    }
  }

  @Test
  void requiredAttributesAreHeadingLevelImageIdAndLinkAddress() {
    assertThat(RichTextSchema.node("heading").attrs().get("level").required()).isTrue();
    assertThat(RichTextSchema.node("image").attrs().get("mediaId").required()).isTrue();
    assertThat(RichTextSchema.mark("link").attrs().get("href").required()).isTrue();
    assertThat(RichTextSchema.mark("link").attrs().get("title").required()).isFalse();
  }

  @Test
  void headingLevelsAreThreeAndFour() {
    assertThat(RichTextSchema.MIN_HEADING_LEVEL).isEqualTo(3);
    assertThat(RichTextSchema.MAX_HEADING_LEVEL).isEqualTo(4);
    var level = RichTextSchema.node("heading").attrs().get("level").check();
    assertThat(level.problem(tools.jackson.databind.node.IntNode.valueOf(3))).isNull();
    assertThat(level.problem(tools.jackson.databind.node.IntNode.valueOf(4))).isNull();
    assertThat(level.problem(tools.jackson.databind.node.IntNode.valueOf(2))).isNotNull();
    assertThat(level.problem(tools.jackson.databind.node.IntNode.valueOf(5))).isNotNull();
  }
}
