package com.ssasr.cms.richtext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.ssasr.cms.testsupport.Json;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

class TextExtractorTest {

  private static String text(String singleQuotedJson) {
    return TextExtractor.extract(Json.of(singleQuotedJson));
  }

  @Test
  void textInOneBlockRunsTogetherSoASplitWordIsOneWord() {
    assertThat(text("{'type':'doc','content':[{'type':'paragraph','content':["
        + "{'type':'text','text':'a pa'},{'type':'text','text':'tent','marks':[{'type':'bold'}]},{'type':'text','text':' here'}]}]}"))
        .isEqualTo("a patent here\n\n");
  }

  @Test
  void blocksAreSeparatedByLineBreaksSoPhrasesNeverFormAcrossThem() {
    String result = text("{'type':'doc','content':["
        + "{'type':'paragraph','content':[{'type':'text','text':'early'}]},"
        + "{'type':'paragraph','content':[{'type':'text','text':'detection'}]}]}");
    assertThat(result).isEqualTo("early\n\ndetection\n\n");
    assertThat(result).doesNotContain("early detection");
  }

  @Test
  void aHardBreakIsALineBreak() {
    assertThat(text("{'type':'doc','content':[{'type':'paragraph','content':["
        + "{'type':'text','text':'a'},{'type':'hardBreak'},{'type':'text','text':'b'}]}]}")).isEqualTo("a\nb\n\n");
  }

  @Test
  void headingsListsQuotesAndTablesAreAllRead() {
    String result = text("{'type':'doc','content':["
        + "{'type':'heading','attrs':{'level':3},'content':[{'type':'text','text':'Head'}]},"
        + "{'type':'bulletList','content':[{'type':'listItem','content':[{'type':'paragraph','content':[{'type':'text','text':'one'}]}]},"
        + "{'type':'listItem','content':[{'type':'paragraph','content':[{'type':'text','text':'two'}]}]}]},"
        + "{'type':'blockquote','content':[{'type':'paragraph','content':[{'type':'text','text':'quoted'}]}]},"
        + "{'type':'table','content':[{'type':'tableRow','content':["
        + "{'type':'tableHeader','content':[{'type':'paragraph','content':[{'type':'text','text':'H'}]}]},"
        + "{'type':'tableCell','content':[{'type':'paragraph','content':[{'type':'text','text':'C'}]}]}]}]}]}");
    assertThat(result.lines().filter(l -> !l.isBlank()).toList()).containsExactly("Head", "one", "two", "quoted", "H", "C");
  }

  @Test
  void imagesAndAttributesAddNothing() {
    assertThat(text("{'type':'doc','content':[{'type':'paragraph','content':["
        + "{'type':'text','text':'before '},{'type':'image','attrs':{'mediaId':5,'alt':'a patent claim','src':'patent.png'}},{'type':'text','text':' after'}]}]}"))
        .isEqualTo("before  after\n\n");
    assertThat(text("{'type':'doc','content':[{'type':'heading','attrs':{'level':3,'title':'clinical'},'content':[{'type':'text','text':'x'}]}]}"))
        .doesNotContain("clinical");
    assertThat(text("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'link','marks':["
        + "{'type':'link','attrs':{'href':'/patent','title':'guaranteed'}}]}]}]}")).isEqualTo("link\n\n");
  }

  @Test
  void nothingThrowsForMissingOrBrokenInput() {
    assertThat(TextExtractor.extract(null)).isEmpty();
    assertThat(TextExtractor.extract(Json.of("null"))).isEmpty();
    assertThat(text("[1,2,3]")).isEmpty();
    assertThat(text("'just a string'")).isEmpty();
    assertThat(text("{}")).isEmpty();
    assertThat(text("{'type':5,'content':'x'}")).isEmpty();
    assertThat(text("{'type':'doc','content':[null,5,'x',{'type':'text'},{'type':'text','text':7}]}")).isEmpty();
  }

  @Test
  void readsText_evenWhenTheTypeIsNotAllowedInTheSchema() {
    // Lenient on purpose: it also runs on bodies stored before a rule changed.
    assertThat(text("{'type':'doc','content':[{'type':'codeBlock','content':[{'type':'text','text':'old code'}]}]}")).isEqualTo("old code");
  }

  @Test
  void aVeryDeepDocumentDoesNotOverflowTheStack() {
    ObjectNode root = JsonNodeFactory.instance.objectNode().put("type", "doc");
    ObjectNode current = root;
    for (int i = 0; i < 20_000; i++) {
      ObjectNode child = JsonNodeFactory.instance.objectNode().put("type", "blockquote");
      ArrayNode content = current.putArray("content");
      content.add(child);
      current = child;
    }
    assertThatCode(() -> TextExtractor.extract(root)).doesNotThrowAnyException();
  }

  @Test
  void theOutputIsCappedForAHugeDocument() {
    ObjectNode paragraph = JsonNodeFactory.instance.objectNode().put("type", "paragraph");
    ArrayNode inline = paragraph.putArray("content");
    for (int i = 0; i < 3; i++) {
      inline.add(JsonNodeFactory.instance.objectNode().put("type", "text").put("text", "x".repeat(600_000)));
    }
    ObjectNode doc = JsonNodeFactory.instance.objectNode().put("type", "doc");
    doc.putArray("content").add(paragraph);
    assertThat(TextExtractor.extract(doc).length()).isLessThanOrEqualTo(1_900_000);
  }
}
