package com.ssasr.cms.richtext;

import com.ssasr.cms.common.config.SsasrProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Finds the Claim_List terms (diagnostic, clinical, patent, ...) in a page title, a section heading and a
 * section body. The list is the {@code ssasr.claim-terms} setting, so it can change without a release.
 *
 * <p>A term matches as a whole word, ignoring case: {@code Patent} matches the term {@code patent}, but
 * {@code patented} and {@code unpatentable} do not. A hyphen in a term also matches the other hyphen and dash
 * characters, and a space in a term matches spaces and tabs, or a single line break (not a blank line, which is a paragraph boundary), so {@code non-invasive} finds
 * "Non&#8209;invasive" and "early&nbsp;detection" finds "early  detection". A term is reported once per field,
 * however often it occurs.
 */
@Component
public class ClaimScanner {

  public static final String TITLE = "title";
  public static final String HEADING = "heading";
  public static final String BODY = "body";

  private record Term(String text, Pattern pattern) {}

  private final List<Term> terms;

  @Autowired
  public ClaimScanner(SsasrProperties properties) {
    this(properties.claimTerms());
  }

  /** For tests and other callers that have the list at hand. */
  ClaimScanner(List<String> claimTerms) {
    this.terms = claimTerms.stream().filter(t -> t != null && !t.isBlank()).map(String::trim).map(t -> new Term(t, compile(t))).toList();
  }

  public List<ClaimWarning> scanTitle(String title) {
    return scan(TITLE, null, title);
  }

  /** Scans a section's heading and body. */
  public List<ClaimWarning> scanSection(long sectionId, String heading, JsonNode body) {
    List<ClaimWarning> found = new ArrayList<>(scan(HEADING, sectionId, heading));
    found.addAll(scan(BODY, sectionId, TextExtractor.extract(body)));
    return found;
  }

  /**
   * Scans a component section (layout spec, Requirement 11.7): its heading, and the texts a Visitor reads in its
   * configuration as its body. The texts are separate paragraphs, so a term never spans two of them.
   */
  public List<ClaimWarning> scanTexts(long sectionId, String heading, List<String> texts) {
    List<ClaimWarning> found = new ArrayList<>(scan(HEADING, sectionId, heading));
    found.addAll(scan(BODY, sectionId, String.join("\n\n", texts)));
    return found;
  }

  /** The terms of {@code text}, as warnings for {@code field}. Empty for null or blank text. */
  public List<ClaimWarning> scan(String field, Long sectionId, String text) {
    List<ClaimWarning> found = new ArrayList<>();
    if (text == null || text.isBlank()) {
      return found;
    }
    for (Term term : terms) {
      if (term.pattern().matcher(text).find()) {
        found.add(new ClaimWarning(term.text(), field, sectionId));
      }
    }
    return found;
  }

  private static Pattern compile(String term) {
    StringBuilder regex = new StringBuilder("(?<![\\p{L}\\p{N}])");
    for (int i = 0; i < term.length(); ) {
      int c = term.codePointAt(i);
      i += Character.charCount(c);
      if (Character.isWhitespace(c)) {
        while (i < term.length() && Character.isWhitespace(term.codePointAt(i))) {
          i += Character.charCount(term.codePointAt(i));
        }
        regex.append("(?:\\h+|\\h*\\R\\h*)"); // spaces and tabs, or one line break; never a blank line (a paragraph boundary)
      } else if (c == '-') {
        regex.append("[\\-\\u2010-\\u2015]");
      } else {
        regex.append(Pattern.quote(new String(Character.toChars(c))));
      }
    }
    regex.append("(?![\\p{L}\\p{N}])");
    return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
  }
}
