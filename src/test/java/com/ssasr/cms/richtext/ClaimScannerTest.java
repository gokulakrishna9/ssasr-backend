package com.ssasr.cms.richtext;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.testsupport.Json;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The Claim_List check (Requirement 6.8): whole words, any case, reported once per field. */
class ClaimScannerTest {

  /** The list from application.yml, which is what production uses. */
  private static final List<String> TERMS = List.of(
      "diagnostic", "clinical", "commercial", "validated", "patent", "breakthrough", "revolutionary",
      "AI-powered", "non-invasive", "early detection", "investor return", "guaranteed");

  private final ClaimScanner scanner = new ClaimScanner(TERMS);

  private static List<String> terms(List<ClaimWarning> warnings) {
    return warnings.stream().map(ClaimWarning::term).toList();
  }

  @Test
  void everyTermIsFoundInPlainText() {
    for (String term : TERMS) {
      assertThat(terms(scanner.scan("body", null, "We offer a " + term + " method."))).as(term).containsExactly(term);
    }
  }

  @Test
  void caseDoesNotMatter() {
    assertThat(terms(scanner.scan("title", null, "PATENT"))).containsExactly("patent");
    assertThat(terms(scanner.scan("title", null, "Early Detection"))).containsExactly("early detection");
    assertThat(terms(scanner.scan("title", null, "ai-POWERED tools"))).containsExactly("AI-powered");
    assertThat(terms(scanner.scan("title", null, "Revolutionary"))).containsExactly("revolutionary");
  }

  @Test
  void onlyWholeWordsMatch() {
    for (String text : List.of("patents", "patented", "unpatentable", "preclinical", "clinically", "commercialization",
        "diagnostics", "validate", "validation", "guarantee", "breakthroughs", "xpatent", "patentx", "patent9", "9patent", "Patént")) {
      assertThat(scanner.scan("body", null, text)).as(text).isEmpty();
    }
    for (String text : List.of("patent.", "(patent)", "\"patent\"", "patent, pending", "a patent", "patent-pending", "the-patent", "patent\nnext", "patent:")) {
      assertThat(terms(scanner.scan("body", null, text))).as(text).containsExactly("patent");
    }
  }

  @Test
  void hyphenAndSpaceInATermMatchTheirLookalikes() {
    for (String text : List.of("non-invasive", "Non\u2011invasive", "non\u2010invasive", "non\u2013invasive", "non\u2014invasive")) {
      assertThat(terms(scanner.scan("body", null, text))).as(text).containsExactly("non-invasive");
    }
    for (String text : List.of("early detection", "early  detection", "early\tdetection", "early\ndetection", "early\u00a0detection")) {
      assertThat(terms(scanner.scan("body", null, text))).as(text).containsExactly("early detection");
    }
    assertThat(scanner.scan("body", null, "earlydetection")).isEmpty();
    assertThat(scanner.scan("body", null, "early\n\ndetection")).as("a blank line is a paragraph boundary").isEmpty();
    assertThat(scanner.scan("body", null, "early\n \n detection")).isEmpty();
    assertThat(scanner.scan("body", null, "non invasive")).isEmpty();
  }

  @Test
  void aTermIsReportedOncePerFieldHoweverOftenItAppears() {
    List<ClaimWarning> found = scanner.scan("body", 7L, "patent patent PATENT and a clinical clinical");
    assertThat(terms(found)).as("in the order of the list").containsExactly("clinical", "patent");
    assertThat(found).allSatisfy(w -> {
      assertThat(w.field()).isEqualTo("body");
      assertThat(w.sectionId()).isEqualTo(7L);
    });
  }

  @Test
  void severalTermsAreAllReportedInTheOrderOfTheList() {
    assertThat(terms(scanner.scan("body", null, "guaranteed and validated and diagnostic")))
        .containsExactly("diagnostic", "validated", "guaranteed");
  }

  @Test
  void aPageTitleIsReportedAsTitleWithNoSection() {
    assertThat(scanner.scanTitle("A revolutionary patent")).containsExactly(
        new ClaimWarning("patent", "title", null), new ClaimWarning("revolutionary", "title", null));
  }

  @Test
  void aSectionIsScannedForItsHeadingAndItsBodySeparately() {
    var body = Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'A guaranteed result.'}]}]}");
    List<ClaimWarning> found = scanner.scanSection(12L, "Clinical notes", body);
    assertThat(found).containsExactly(new ClaimWarning("clinical", "heading", 12L), new ClaimWarning("guaranteed", "body", 12L));
  }

  @Test
  void aSplitWordInBoldIsStillOneWord() {
    var body = Json.of("{'type':'doc','content':[{'type':'paragraph','content':["
        + "{'type':'text','text':'a pa'},{'type':'text','text':'tent','marks':[{'type':'bold'}]}]}]}");
    assertThat(terms(scanner.scanSection(1L, null, body))).containsExactly("patent");
  }

  @Test
  void aPhraseNeverFormsAcrossTwoParagraphs() {
    var body = Json.of("{'type':'doc','content':["
        + "{'type':'paragraph','content':[{'type':'text','text':'early'}]},"
        + "{'type':'paragraph','content':[{'type':'text','text':'detection'}]}]}");
    assertThat(scanner.scanSection(1L, null, body)).isEmpty();
  }

  @Test
  void anImageAndItsAttributesAreNotText() {
    var body = Json.of("{'type':'doc','content':[{'type':'paragraph','content':["
        + "{'type':'image','attrs':{'mediaId':5,'alt':'a patent claim, clinical and guaranteed'}}]}]}");
    assertThat(scanner.scanSection(1L, null, body)).isEmpty();
  }

  @Test
  void aLinkAddressIsNotText() {
    var body = Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'read more','marks':["
        + "{'type':'link','attrs':{'href':'https://example.org/patent','title':'clinical'}}]}]}]}");
    assertThat(scanner.scanSection(1L, null, body)).isEmpty();
  }

  @Test
  void nothingIsReportedForMissingOrBlankText() {
    assertThat(scanner.scan("body", null, null)).isEmpty();
    assertThat(scanner.scan("body", null, "")).isEmpty();
    assertThat(scanner.scan("body", null, "   \n ")).isEmpty();
    assertThat(scanner.scanTitle(null)).isEmpty();
    assertThat(scanner.scanSection(1L, null, null)).isEmpty();
    assertThat(scanner.scanSection(1L, "", Json.of("{'type':'doc'}"))).isEmpty();
  }

  @Test
  void theTermsComeFromTheSettingsSoTheListCanChange() {
    ClaimScanner custom = new ClaimScanner(List.of("miracle cure", "  ", "", "100% safe"));
    assertThat(terms(custom.scan("body", null, "A Miracle   Cure, 100% safe."))).containsExactly("miracle cure", "100% safe");
    assertThat(custom.scan("body", null, "patent")).as("the default terms are not built in").isEmpty();
    assertThat(new ClaimScanner(List.of()).scan("body", null, "patent")).isEmpty();
  }

  @Test
  void aTermIsTextNotARegularExpression() {
    ClaimScanner custom = new ClaimScanner(List.of("a.b", "C++", "x|y", "(z)", "[q]"));
    assertThat(custom.scan("body", null, "axb")).isEmpty();
    assertThat(terms(custom.scan("body", null, "a.b"))).containsExactly("a.b");
    assertThat(terms(custom.scan("body", null, "We use C++ here"))).containsExactly("C++");
    assertThat(custom.scan("body", null, "x")).isEmpty();
    assertThat(terms(custom.scan("body", null, "x|y"))).containsExactly("x|y");
    assertThat(terms(custom.scan("body", null, "see (z) and [q]"))).containsExactly("(z)", "[q]");
  }
}
