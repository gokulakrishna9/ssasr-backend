package com.ssasr.cms.richtext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.richtext.RichTextValidator.Invalid;
import com.ssasr.cms.richtext.RichTextValidator.Limits;
import com.ssasr.cms.richtext.RichTextValidator.Result;
import com.ssasr.cms.richtext.RichTextValidator.Valid;
import com.ssasr.cms.testsupport.Json;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

class RichTextValidatorTest {

  private static final Set<Long> IMAGES = Set.of(5L, 6L);

  // ---- helpers ----

  private static Result check(String singleQuotedJson) {
    return RichTextValidator.check(Json.of(singleQuotedJson), IMAGES);
  }

  private static Valid valid(String singleQuotedJson) {
    Result result = check(singleQuotedJson);
    assertThat(result).as("expected valid: %s", singleQuotedJson).isInstanceOf(Valid.class);
    return (Valid) result;
  }

  private static Invalid invalid(String singleQuotedJson) {
    Result result = check(singleQuotedJson);
    assertThat(result).as("expected invalid: %s", singleQuotedJson).isInstanceOf(Invalid.class);
    return (Invalid) result;
  }

  private static void assertInvalidAt(String singleQuotedJson, String expectedPath) {
    assertThat(invalid(singleQuotedJson).path()).as(singleQuotedJson).isEqualTo(expectedPath);
  }

  /** A document with one paragraph holding the given inline JSON. */
  private static String para(String inline) {
    return "{'type':'doc','content':[{'type':'paragraph','content':[" + inline + "]}]}";
  }

  private static String block(String block) {
    return "{'type':'doc','content':[" + block + "]}";
  }

  // ---- what is allowed ----

  @Test
  void aBareDocumentIsValid() {
    Valid v = valid("{'type':'doc'}");
    assertThat(v.json()).isEqualTo("{\"type\":\"doc\"}");
    assertThat(v.mediaIds()).isEmpty();
  }

  @Test
  void everyBlockAndInlineNodeTypeIsAccepted() {
    valid(block("{'type':'paragraph'}"));
    valid(para("{'type':'text','text':'Hello'}"));
    valid(para("{'type':'text','text':'a'},{'type':'hardBreak'},{'type':'text','text':'b'}"));
    valid(para("{'type':'image','attrs':{'mediaId':5}}"));
    valid(block("{'type':'heading','attrs':{'level':3},'content':[{'type':'text','text':'H3'}]}"));
    valid(block("{'type':'heading','attrs':{'level':4},'content':[{'type':'text','text':'a'},{'type':'hardBreak'}]}"));
    valid(block("{'type':'horizontalRule'}"));
    valid(block("{'type':'blockquote','content':[{'type':'paragraph','content':[{'type':'text','text':'q'}]}]}"));
    valid(block("{'type':'bulletList','content':[{'type':'listItem','content':[{'type':'paragraph'}]}]}"));
    valid(block("{'type':'orderedList','attrs':{'start':3},'content':[{'type':'listItem','content':[{'type':'paragraph'}]}]}"));
    valid(block("{'type':'table','content':[{'type':'tableRow','content':["
        + "{'type':'tableHeader','attrs':{'colspan':2,'rowspan':1},'content':[{'type':'paragraph'}]},"
        + "{'type':'tableCell','content':[{'type':'paragraph'}]}]}]}"));
  }

  @Test
  void everyMarkIsAccepted() {
    for (String mark : List.of("bold", "italic", "underline")) {
      valid(para("{'type':'text','text':'x','marks':[{'type':'" + mark + "'}]}"));
    }
    valid(para("{'type':'text','text':'x','marks':[{'type':'bold'},{'type':'italic'},{'type':'underline'},"
        + "{'type':'link','attrs':{'href':'https://example.org','title':'T'}}]}"));
  }

  @Test
  void listsMayNestAndQuotesAndCellsMayHoldLists() {
    String item = "{'type':'listItem','content':[{'type':'paragraph'},"
        + "{'type':'bulletList','content':[{'type':'listItem','content':[{'type':'paragraph'}]}]}]}";
    valid(block("{'type':'bulletList','content':[" + item + "]}"));
    valid(block("{'type':'blockquote','content':[{'type':'bulletList','content':[{'type':'listItem','content':[{'type':'paragraph'}]}]}]}"));
    valid(block("{'type':'table','content':[{'type':'tableRow','content':[{'type':'tableCell','content':["
        + "{'type':'orderedList','content':[{'type':'listItem','content':[{'type':'paragraph'}]}]}]}]}]}"));
  }

  @Test
  void textKeepsUnicodeEmojiAndMarkupCharactersExactly() {
    String text = "Caf\u00e9 \u0c24\u0c46\u0c32\u0c41\u0c17\u0c41 \uD83D\uDE00 <b>not html</b> & \"quoted\" \\ back";
    ObjectNode doc = (ObjectNode) Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text'}]}]}");
    ((ObjectNode) doc.get("content").get(0).get("content").get(0)).put("text", text);
    Valid v = (Valid) RichTextValidator.check(doc, IMAGES);
    assertThat(v.body().get("content").get(0).get("content").get(0).get("text").stringValue()).isEqualTo(text);
    assertThat(Json.parse(v.json())).isEqualTo(v.body());
  }

  @Test
  void imagesAreCollectedByTheirIds() {
    Valid v = valid(para("{'type':'image','attrs':{'mediaId':5}},{'type':'image','attrs':{'mediaId':6}},{'type':'image','attrs':{'mediaId':5}}"));
    assertThat(v.mediaIds()).containsExactlyInAnyOrder(5L, 6L);
  }

  @Test
  void everyAllowedLinkAddressIsAccepted() {
    for (String href : List.of("https://example.org/a?b=1", "http://example.org", "mailto:info@ssasr.org", "tel:+918762261769", "/biophoton/about")) {
      valid(para("{'type':'text','text':'l','marks':[{'type':'link','attrs':{'href':'" + href + "'}}]}"));
    }
  }

  // ---- the real editor ----

  @Test
  void whatTheTipTapEditorWritesIsAccepted() {
    JsonNode fromEditor = Json.resource("richtext/editor-output.json");
    Valid v = (Valid) RichTextValidator.check(fromEditor, Set.of(5L));
    assertThat(v.mediaIds()).containsExactly(5L);
  }

  @Test
  void theStoredFormOfEditorOutputHasNoNullsNoEmptyAttributesAndNoEditorOnlyFields() {
    JsonNode fromEditor = Json.resource("richtext/editor-output.json");
    String raw = fromEditor.toString();
    // The editor really does write these as null: they must be there to prove the point.
    assertThat(raw).contains("\"type\":null").contains("\"colwidth\":null").contains("\"align\":null").contains("\"title\":null");

    Valid v = (Valid) RichTextValidator.check(fromEditor, Set.of(5L));
    assertThat(v.json()).doesNotContain("null").doesNotContain("colwidth").doesNotContain("align").doesNotContain("\"attrs\":{}");
    assertThat(v.json()).doesNotContain("\"content\":[]");
    // What matters is kept.
    assertThat(v.json()).contains("\"start\":3").contains("\"colspan\":2").contains("\"rowspan\":2").contains("\"level\":4")
        .contains("\"href\":\"https://example.org/a?b=1\"").contains("\"title\":\"A title\"").contains("\"mediaId\":5");
  }

  @Test
  void validatingTheStoredFormAgainGivesTheSameTree() {
    Valid first = (Valid) RichTextValidator.check(Json.resource("richtext/editor-output.json"), Set.of(5L));
    Valid second = (Valid) RichTextValidator.check(first.body(), Set.of(5L));
    assertThat(second.body()).isEqualTo(first.body());
    assertThat(second.json()).isEqualTo(first.json());
    assertThat(Json.parse(first.json())).isEqualTo(first.body());
  }

  // ---- attributes the editor writes as null ----

  @Test
  void nullAttributesAreDroppedButARealValueIsStillRefused() {
    Valid dropped = valid(block("{'type':'orderedList','attrs':{'start':1,'type':null},'content':[{'type':'listItem','content':[{'type':'paragraph'}]}]}"));
    assertThat(dropped.json()).doesNotContain("null").contains("\"start\":1");
    valid(block("{'type':'orderedList','attrs':{'start':null,'type':null},'content':[{'type':'listItem'}]}"));

    assertInvalidAt(block("{'type':'orderedList','attrs':{'type':'a'},'content':[]}"), "/content/0/attrs/type");
    assertInvalidAt(block("{'type':'table','content':[{'type':'tableRow','content':[{'type':'tableCell','attrs':{'colwidth':[100]}}]}]}"),
        "/content/0/content/0/content/0/attrs/colwidth");
    assertInvalidAt(block("{'type':'table','content':[{'type':'tableRow','content':[{'type':'tableCell','attrs':{'align':'center'}}]}]}"),
        "/content/0/content/0/content/0/attrs/align");
  }

  @Test
  void requiredAttributesMayNotBeNull() {
    assertInvalidAt(block("{'type':'heading','attrs':{'level':null}}"), "/content/0/attrs/level");
    assertInvalidAt(para("{'type':'image','attrs':{'mediaId':null}}"), "/content/0/content/0/attrs/mediaId");
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':null}}]}"), "/content/0/content/0/marks/0/attrs/href");
  }

  @Test
  void anAbsentEmptyOrNullAttrsObjectAllMeanNoAttributes() {
    for (String attrs : List.of("", ",'attrs':{}", ",'attrs':null")) {
      Valid v = valid(block("{'type':'paragraph'" + attrs + "}"));
      assertThat(v.json()).doesNotContain("attrs");
    }
  }

  // ---- node types ----

  @Test
  void anUnknownNodeTypeIsRefusedAtItsTypeField() {
    for (String type : List.of("codeBlock", "script", "iframe", "taskList", "details", "mathematics", "Paragraph", "PARAGRAPH", "image2", "", " ", "html", "div")) {
      assertInvalidAt(block("{'type':'" + type + "'}"), "/content/0/type");
    }
  }

  @Test
  void aNodeTypeThatMayNotSitInItsParentIsRefusedAtItsTypeField() {
    assertInvalidAt(block("{'type':'bulletList','content':[{'type':'listItem','content':[{'type':'heading','attrs':{'level':3}}]}]}"),
        "/content/0/content/0/content/0/type");
    assertInvalidAt(block("{'type':'listItem'}"), "/content/0/type");
    assertInvalidAt(block("{'type':'text','text':'directly in the document'}"), "/content/0/type");
    assertInvalidAt(block("{'type':'hardBreak'}"), "/content/0/type");
    assertInvalidAt(block("{'type':'image','attrs':{'mediaId':5}}"), "/content/0/type");
    assertInvalidAt(block("{'type':'table','content':[{'type':'paragraph'}]}"), "/content/0/content/0/type");
    assertInvalidAt(block("{'type':'table','content':[{'type':'tableRow','content':[{'type':'paragraph'}]}]}"), "/content/0/content/0/content/0/type");
    assertInvalidAt(block("{'type':'heading','attrs':{'level':3},'content':[{'type':'image','attrs':{'mediaId':5}}]}"), "/content/0/content/0/type");
    assertInvalidAt(block("{'type':'blockquote','content':[{'type':'blockquote'}]}"), "/content/0/content/0/type");
    assertInvalidAt(block("{'type':'paragraph','content':[{'type':'paragraph'}]}"), "/content/0/content/0/type");
    assertInvalidAt(block("{'type':'doc'}"), "/content/0/type");
  }

  @Test
  void theRootMustBeADocumentObject() {
    assertThat(RichTextValidator.check(null, IMAGES)).isEqualTo(new Invalid("", "is required"));
    assertThat(RichTextValidator.check(tools.jackson.databind.node.NullNode.instance, IMAGES)).isEqualTo(new Invalid("", "is required"));
    assertThat(RichTextValidator.check(tools.jackson.databind.node.MissingNode.getInstance(), IMAGES)).isEqualTo(new Invalid("", "is required"));
    assertInvalidAt("[]", "");
    assertInvalidAt("'text'", "");
    assertInvalidAt("42", "");
    assertInvalidAt("{}", "/type");
    assertInvalidAt("{'type':5}", "/type");
    assertInvalidAt("{'type':'paragraph'}", "/type");
    assertThat(invalid("{'type':'paragraph'}").message()).contains("doc");
  }

  // ---- keys ----

  @Test
  void anUnknownKeyOnANodeIsRefusedAtThatKey() {
    for (String key : List.of("style", "class", "id", "html", "onclick", "innerHTML", "__proto__", "attributes")) {
      assertInvalidAt(block("{'type':'paragraph','" + key + "':'x'}"), "/content/0/" + key);
    }
    assertInvalidAt("{'type':'doc','extra':true}", "/extra");
  }

  @Test
  void textAndMarksBelongToTextNodesOnly() {
    assertInvalidAt(block("{'type':'paragraph','text':'x'}"), "/content/0/text");
    assertInvalidAt(block("{'type':'paragraph','marks':[]}"), "/content/0/marks");
    assertInvalidAt(para("{'type':'hardBreak','text':'x'}"), "/content/0/content/0/text");
    assertInvalidAt(para("{'type':'text','text':'x','content':[]}"), "/content/0/content/0/content");
    assertInvalidAt(block("{'type':'horizontalRule','content':[]}"), "/content/0/content");
    assertInvalidAt(para("{'type':'image','attrs':{'mediaId':5},'content':[{'type':'text','text':'x'}]}"), "/content/0/content/0/content");
  }

  @Test
  void aContentFieldThatIsNotAListIsRefused() {
    assertInvalidAt(block("{'type':'paragraph','content':{'type':'text','text':'x'}}"), "/content/0/content");
    assertInvalidAt(block("{'type':'paragraph','content':'x'}"), "/content/0/content");
    assertInvalidAt("{'type':'doc','content':{}}", "/content");
    assertInvalidAt("{'type':'doc','content':[1]}", "/content/0");
    assertInvalidAt("{'type':'doc','content':['text']}", "/content/0");
    assertInvalidAt("{'type':'doc','content':[null]}", "/content/0");
    valid("{'type':'doc','content':null}");
    valid("{'type':'doc','content':[]}");
  }

  // ---- attributes ----

  @Test
  void anUnknownAttributeIsRefusedAtThatAttribute() {
    assertInvalidAt(block("{'type':'paragraph','attrs':{'textAlign':'left'}}"), "/content/0/attrs/textAlign");
    assertInvalidAt(block("{'type':'paragraph','attrs':{'onclick':'x()'}}"), "/content/0/attrs/onclick");
    assertInvalidAt(block("{'type':'heading','attrs':{'level':3,'id':'h'}}"), "/content/0/attrs/id");
    assertInvalidAt(para("{'type':'image','attrs':{'mediaId':5,'src':'https://evil.example/x.png'}}"), "/content/0/content/0/attrs/src");
    assertInvalidAt(para("{'type':'image','attrs':{'mediaId':5,'alt':'a'}}"), "/content/0/content/0/attrs/alt");
    assertInvalidAt(para("{'type':'image','attrs':{'mediaId':5,'title':'a'}}"), "/content/0/content/0/attrs/title");
    assertInvalidAt(para("{'type':'image','attrs':{'mediaId':5,'width':100}}"), "/content/0/content/0/attrs/width");
    assertInvalidAt(block("{'type':'table','attrs':{'class':'wide'}}"), "/content/0/attrs/class");
    assertInvalidAt(block("{'type':'table','content':[{'type':'tableRow','content':[{'type':'tableCell','attrs':{'style':'x'}}]}]}"),
        "/content/0/content/0/content/0/attrs/style");
    assertInvalidAt(para("{'type':'text','text':'x','attrs':{'a':1}}"), "/content/0/content/0/attrs/a");
    assertInvalidAt(block("{'type':'horizontalRule','attrs':{'a':1}}"), "/content/0/attrs/a");
  }

  @Test
  void anAttrsFieldThatIsNotAnObjectIsRefused() {
    assertInvalidAt(block("{'type':'paragraph','attrs':'x'}"), "/content/0/attrs");
    assertInvalidAt(block("{'type':'paragraph','attrs':[]}"), "/content/0/attrs");
    assertInvalidAt(block("{'type':'paragraph','attrs':5}"), "/content/0/attrs");
  }

  @Test
  void headingLevelMustBeThreeOrFour() {
    for (String level : List.of("1", "2", "5", "6", "0", "-1", "3.5", "3.0", "'3'", "'h3'", "true", "[]", "{}", "99999999999")) {
      assertInvalidAt(block("{'type':'heading','attrs':{'level':" + level + "}}"), "/content/0/attrs/level");
    }
    assertInvalidAt(block("{'type':'heading'}"), "/content/0/attrs/level");
    assertInvalidAt(block("{'type':'heading','attrs':{}}"), "/content/0/attrs/level");
    assertThat(invalid(block("{'type':'heading','attrs':{'level':1}}")).message()).contains("3").contains("4");
  }

  @Test
  void tableSpansAreOneToTwenty() {
    for (String span : List.of("0", "21", "-1", "1.5", "'2'", "true")) {
      String cell = "{'type':'tableCell','attrs':{'colspan':" + span + "}}";
      assertInvalidAt(block("{'type':'table','content':[{'type':'tableRow','content':[" + cell + "]}]}"), "/content/0/content/0/content/0/attrs/colspan");
      String header = "{'type':'tableHeader','attrs':{'rowspan':" + span + "}}";
      assertInvalidAt(block("{'type':'table','content':[{'type':'tableRow','content':[" + header + "]}]}"), "/content/0/content/0/content/0/attrs/rowspan");
    }
    valid(block("{'type':'table','content':[{'type':'tableRow','content':[{'type':'tableCell','attrs':{'colspan':1,'rowspan':20}}]}]}"));
  }

  @Test
  void aListStartMustBeAPositiveWholeNumber() {
    for (String start : List.of("0", "-1", "100000", "'1'", "1.5", "true")) {
      assertInvalidAt(block("{'type':'orderedList','attrs':{'start':" + start + "},'content':[]}"), "/content/0/attrs/start");
    }
    valid(block("{'type':'orderedList','attrs':{'start':99999}}"));
  }

  // ---- marks ----

  @Test
  void anUnknownMarkIsRefusedAtItsTypeField() {
    for (String mark : List.of("code", "strike", "highlight", "textStyle", "subscript", "superscript", "Bold", "BOLD", "")) {
      assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'" + mark + "'}]}"), "/content/0/content/0/marks/0/type");
    }
  }

  @Test
  void theIndexOfTheFailingMarkIsInThePath() {
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'bold'},{'type':'strike'}]}"), "/content/0/content/0/marks/1/type");
    assertInvalidAt(para("{'type':'text','text':'a'},{'type':'text','text':'x','marks':[{'type':'bold'},{'type':'italic'},{'type':'code'}]}"),
        "/content/0/content/1/marks/2/type");
  }

  @Test
  void aMarkMayNotBeUsedTwiceOnTheSameText() {
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'bold'},{'type':'bold'}]}"), "/content/0/content/0/marks/1/type");
    assertThat(invalid(para("{'type':'text','text':'x','marks':[{'type':'bold'},{'type':'bold'}]}")).message()).contains("twice");
  }

  @Test
  void aBadMarksFieldIsRefused() {
    assertInvalidAt(para("{'type':'text','text':'x','marks':{'type':'bold'}}"), "/content/0/content/0/marks");
    assertInvalidAt(para("{'type':'text','text':'x','marks':'bold'}"), "/content/0/content/0/marks");
    assertInvalidAt(para("{'type':'text','text':'x','marks':['bold']}"), "/content/0/content/0/marks/0");
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{}]}"), "/content/0/content/0/marks/0/type");
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'bold','color':'red'}]}"), "/content/0/content/0/marks/0/color");
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'bold','attrs':{'a':1}}]}"), "/content/0/content/0/marks/0/attrs/a");
    Valid noMarks = valid(para("{'type':'text','text':'x','marks':[]}"));
    assertThat(noMarks.json()).doesNotContain("marks");
  }

  @Test
  void aLinkNeedsAnAllowedAddressAndNothingElse() {
    String design = "{'type':'doc','content':[{'type':'paragraph'},{'type':'paragraph'},{'type':'paragraph'},{'type':'paragraph','content':["
        + "{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'javascript:alert(1)'}}]}]}]}";
    assertThat(invalid(design).path()).as("the example of the design document").isEqualTo("/content/3/content/0/marks/0/attrs/href");

    for (String href : List.of("javascript:alert(1)", "data:text/html,x", "//evil.example", "/\\\\evil.example", "ftp://x.org", "example.org", "https://u:p@x.org")) {
      assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'" + href + "'}}]}"), "/content/0/content/0/marks/0/attrs/href");
    }
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'link'}]}"), "/content/0/content/0/marks/0/attrs/href");
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{}}]}"), "/content/0/content/0/marks/0/attrs/href");
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':5}}]}"), "/content/0/content/0/marks/0/attrs/href");
    for (String extra : List.of("target", "rel", "class", "style", "onclick")) {
      assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'/a','" + extra + "':'v'}}]}"),
          "/content/0/content/0/marks/0/attrs/" + extra);
    }
  }

  @Test
  void aLinkTitleIsShortPlainText() {
    valid(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'/a','title':null}}]}"));
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'/a','title':5}}]}"), "/content/0/content/0/marks/0/attrs/title");
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'/a','title':'" + "t".repeat(301) + "'}}]}"),
        "/content/0/content/0/marks/0/attrs/title");
    assertInvalidAt(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'/a','title':'line\\nbreak'}}]}"),
        "/content/0/content/0/marks/0/attrs/title");
    valid(para("{'type':'text','text':'x','marks':[{'type':'link','attrs':{'href':'/a','title':'" + "t".repeat(300) + "'}}]}"));
  }

  // ---- text ----

  @Test
  void aTextNodeNeedsNonEmptyText() {
    assertInvalidAt(para("{'type':'text'}"), "/content/0/content/0/text");
    assertInvalidAt(para("{'type':'text','text':''}"), "/content/0/content/0/text");
    assertInvalidAt(para("{'type':'text','text':null}"), "/content/0/content/0/text");
    assertInvalidAt(para("{'type':'text','text':5}"), "/content/0/content/0/text");
    assertInvalidAt(para("{'type':'text','text':['a']}"), "/content/0/content/0/text");
  }

  // ---- images ----

  @Test
  void anImageNeedsTheIdOfAnExistingUpload() {
    String at = "/content/0/content/0/attrs/mediaId";
    assertInvalidAt(para("{'type':'image'}"), at);
    assertInvalidAt(para("{'type':'image','attrs':{}}"), at);
    for (String id : List.of("'5'", "0", "-1", "1.5", "true", "[5]", "{}", "9223372036854775808", "99")) {
      assertInvalidAt(para("{'type':'image','attrs':{'mediaId':" + id + "}}"), at);
    }
    assertThat(invalid(para("{'type':'image','attrs':{'mediaId':99}}")).message()).contains("does not exist");
    assertInvalidAt(para("{'type':'image','attrs':{'mediaId':5}},{'type':'image','attrs':{'mediaId':99}}"), "/content/0/content/1/attrs/mediaId");
  }

  @Test
  void anImageThatExistsOnlyInTheGivenSetIsAccepted() {
    assertThat(RichTextValidator.check(Json.of(para("{'type':'image','attrs':{'mediaId':7}}")), Set.of(7L))).isInstanceOf(Valid.class);
    assertThat(RichTextValidator.check(Json.of(para("{'type':'image','attrs':{'mediaId':7}}")), Set.of())).isInstanceOf(Invalid.class);
  }

  // ---- order of problems ----

  @Test
  void theFirstProblemInDocumentOrderIsReported() {
    String doc = "{'type':'doc','content':["
        + "{'type':'paragraph'},"
        + "{'type':'heading','attrs':{'level':1}},"
        + "{'type':'script'},"
        + "{'type':'paragraph','content':[{'type':'text','text':'x','marks':[{'type':'code'}]}]}]}";
    assertThat(invalid(doc).path()).isEqualTo("/content/1/attrs/level");
  }

  @Test
  void withinOneNodeTheTypeComesBeforeKeysAttributesAndChildren() {
    assertInvalidAt(block("{'type':'nope','style':'x','attrs':{'a':1},'content':[{'type':'script'}]}"), "/content/0/type");
    assertInvalidAt(block("{'type':'paragraph','style':'x','attrs':{'a':1},'content':[{'type':'script'}]}"), "/content/0/style");
    assertInvalidAt(block("{'type':'paragraph','attrs':{'a':1},'content':[{'type':'script'}]}"), "/content/0/attrs/a");
    assertInvalidAt(block("{'type':'paragraph','content':[{'type':'script'}]}"), "/content/0/content/0/type");
  }

  // ---- limits ----

  @Test
  void theSizeLimitIsTwoHundredKilobytesOfTheStoredForm() {
    String small = para("{'type':'text','text':'" + "a".repeat(200 * 1024 - 300) + "'}");
    assertThat(check(small)).isInstanceOf(Valid.class);
    Invalid tooBig = invalid(para("{'type':'text','text':'" + "a".repeat(200 * 1024) + "'}"));
    assertThat(tooBig.path()).isEmpty();
    assertThat(tooBig.message()).contains("200 KB");
  }

  @Test
  void theSizeIsMeasuredInBytesNotCharacters() {
    // 100,000 two-byte characters are 200,000 bytes (fits); 103,000 are 206,000 bytes (too big), though both are under 200,000 chars.
    assertThat(check(para("{'type':'text','text':'" + "\u00e9".repeat(100_000) + "'}"))).isInstanceOf(Valid.class);
    assertThat(check(para("{'type':'text','text':'" + "\u00e9".repeat(103_000) + "'}"))).isInstanceOf(Invalid.class);
    // Four-byte emoji: 50,000 of them are 200,000 bytes; 52,000 are 208,000 bytes.
    assertThat(check(para("{'type':'text','text':'" + "\uD83D\uDE00".repeat(50_000) + "'}"))).isInstanceOf(Valid.class);
    assertThat(check(para("{'type':'text','text':'" + "\uD83D\uDE00".repeat(52_000) + "'}"))).isInstanceOf(Invalid.class);
  }

  @Test
  void theDepthLimitIsTwelveLevels() {
    // doc, then n pairs of (bulletList, listItem), then paragraph and text: 2n + 3 levels.
    assertThat(check(nestedLists(4))).as("11 levels").isInstanceOf(Valid.class);
    Invalid tooDeep = invalid(nestedLists(5)); // 13 levels
    assertThat(tooDeep.message()).contains("12");
    assertThat(tooDeep.path()).endsWith("/content/0/content/0"); // the text, at level 13
  }

  @Test
  void theDepthAndNodeLimitsCanBeLoweredForATest() {
    RichTextValidator tight = new RichTextValidator(new Limits(10_000, 3, 5));
    assertThat(tight.validate(Json.of(para("{'type':'text','text':'x'}")), IMAGES)).as("3 levels, 3 nodes").isInstanceOf(Valid.class);
    assertThat(tight.validate(Json.of(block("{'type':'blockquote','content':[{'type':'paragraph','content':[{'type':'text','text':'x'}]}]}")), IMAGES))
        .isInstanceOf(Invalid.class);

    RichTextValidator fewNodes = new RichTextValidator(new Limits(10_000, 12, 5));
    String five = "{'type':'doc','content':[{'type':'paragraph'},{'type':'paragraph'},{'type':'paragraph'},{'type':'paragraph'}]}";
    String six = "{'type':'doc','content':[{'type':'paragraph'},{'type':'paragraph'},{'type':'paragraph'},{'type':'paragraph'},{'type':'paragraph'}]}";
    assertThat(fewNodes.validate(Json.of(five), IMAGES)).isInstanceOf(Valid.class);
    Invalid sixth = (Invalid) fewNodes.validate(Json.of(six), IMAGES);
    assertThat(sixth.message()).contains("5 nodes");
    assertThat(sixth.path()).isEqualTo("/content/4");
  }

  private static String nestedLists(int levels) {
    StringBuilder open = new StringBuilder();
    StringBuilder close = new StringBuilder();
    for (int i = 0; i < levels; i++) {
      open.append("{'type':'bulletList','content':[{'type':'listItem','content':[");
      close.insert(0, "]}]}");
    }
    return block(open + "{'type':'paragraph','content':[{'type':'text','text':'deep'}]}" + close);
  }

  // ---- never throws ----

  @Test
  void aVeryDeeplyNestedDocumentIsRefusedWithoutStackOverflow() {
    ObjectNode root = JsonNodeFactory.instance.objectNode().put("type", "doc");
    ObjectNode current = root;
    for (int i = 0; i < 5_000; i++) {
      ObjectNode child = JsonNodeFactory.instance.objectNode().put("type", "blockquote");
      current.putArray("content").add(child);
      current = child;
    }
    assertThatCode(() -> RichTextValidator.check(root, IMAGES)).doesNotThrowAnyException();
    assertThat(RichTextValidator.check(root, IMAGES)).isInstanceOf(Invalid.class);

    ArrayNode deepArray = JsonNodeFactory.instance.arrayNode();
    ArrayNode a = deepArray;
    for (int i = 0; i < 5_000; i++) {
      ArrayNode inner = JsonNodeFactory.instance.arrayNode();
      a.add(inner);
      a = inner;
    }
    assertThat(RichTextValidator.check(deepArray, IMAGES)).isInstanceOf(Invalid.class);
    assertThatCode(() -> RichTextValidator.referencedMediaIds(root)).doesNotThrowAnyException();
  }

  // ---- paths in messages ----

  @Test
  void keysThatAreLongOrOddAreEscapedAndCutInThePath() {
    Invalid slash = invalid(block("{'type':'paragraph','a/b~c':'x'}"));
    assertThat(slash.path()).isEqualTo("/content/0/a~1b~0c");
    Invalid longKey = invalid(block("{'type':'paragraph','" + "k".repeat(500) + "':'x'}"));
    assertThat(longKey.path()).hasSizeLessThan(100).endsWith("...");
    Invalid control = invalid(block("{'type':'paragraph','bad\\u0007key':'x'}"));
    assertThat(control.path()).doesNotContain("\u0007").endsWith("bad?key");
    Invalid type = invalid(block("{'type':'" + "t".repeat(500) + "'}"));
    assertThat(type.message().length()).isLessThan(150);
  }

  // ---- the 400 ----

  @Test
  void requireValidTurnsAProblemIntoABadRequestNamingThePath() {
    JsonNode bad = Json.of(block("{'type':'heading','attrs':{'level':1}}"));
    assertThatThrownBy(() -> RichTextValidator.requireValid(bad, IMAGES))
        .isInstanceOf(InvalidRequestException.class)
        .satisfies(e -> {
          var problem = ((InvalidRequestException) e).errors().get(0);
          assertThat(problem.field()).isEqualTo("body/content/0/attrs/level");
          assertThat(problem.message()).contains("3").contains("4");
        });
    assertThatThrownBy(() -> RichTextValidator.requireValid(Json.of("[]"), IMAGES))
        .satisfies(e -> assertThat(((InvalidRequestException) e).errors().get(0).field()).isEqualTo("body"));
    assertThat(RichTextValidator.requireValid(Json.of("{'type':'doc'}"), IMAGES).json()).isEqualTo("{\"type\":\"doc\"}");
  }

  // ---- the input is not changed and not shared ----

  @Test
  void theInputIsNotModifiedAndTheResultDoesNotShareItsNodes() {
    JsonNode input = Json.resource("richtext/editor-output.json");
    String before = input.toString();
    Valid v = (Valid) RichTextValidator.check(input, Set.of(5L));
    assertThat(input.toString()).isEqualTo(before);

    ((ObjectNode) input.get("content").get(0)).put("type", "script"); // change the input afterwards
    assertThat(v.body().get("content").get(0).get("type").stringValue()).isEqualTo("heading");
  }

  // ---- the ids found before validating ----

  @Test
  void referencedMediaIdsFindsImagesWithoutValidating() {
    JsonNode doc = Json.of("{'type':'doc','content':["
        + "{'type':'paragraph','content':[{'type':'image','attrs':{'mediaId':5}},{'type':'image','attrs':{'mediaId':7}}]},"
        + "{'type':'bulletList','content':[{'type':'listItem','content':[{'type':'paragraph','content':[{'type':'image','attrs':{'mediaId':5}}]}]}]},"
        + "{'type':'whatever','content':[{'type':'image','attrs':{'mediaId':8}}]},"
        + "{'type':'image','attrs':{'mediaId':'9'}},{'type':'image','attrs':{'mediaId':0}},{'type':'image','attrs':{'mediaId':1.5}},"
        + "{'type':'image'},{'type':'image','attrs':null},{'type':'text','text':'mediaId'}]}");
    assertThat(RichTextValidator.referencedMediaIds(doc)).containsExactlyInAnyOrder(5L, 7L, 8L);
    assertThat(RichTextValidator.referencedMediaIds(null)).isEmpty();
    assertThat(RichTextValidator.referencedMediaIds(Json.of("[1,2,3]"))).isEmpty();
  }
}
