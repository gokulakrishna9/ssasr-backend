package com.ssasr.cms.richtext;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Requirement 7.3: which link addresses are allowed. */
class LinkTargetsTest {

  private static final List<String> ALLOWED = List.of(
      "https://example.org",
      "https://example.org/",
      "http://example.org/a/b?c=d&e=f#g",
      "HTTPS://EXAMPLE.ORG/Path",
      "https://example.org:8443/x",
      "https://sub.domain.example.org/a%20b",
      "mailto:info@ssasr.org",
      "mailto:a@b.org?subject=Hello%20there",
      "MAILTO:info@ssasr.org",
      "tel:+918762261769",
      "tel:08762-261-769",
      "/",
      "/about",
      "/biophoton/about/history",
      "/biophoton/research/featured-research?tab=2#top",
      "/" + "a".repeat(LinkTargets.MAX_LENGTH - 1));

  private static final List<String> REFUSED = List.of(
      "",
      " ",
      "javascript:alert(1)",
      "JavaScript:alert(1)",
      "jAvAsCrIpT:alert(1)",
      "java\tscript:alert(1)",
      "java\nscript:alert(1)",
      "java\rscript:alert(1)",
      "\u0001javascript:alert(1)",
      " javascript:alert(1)",
      "&#106;avascript:alert(1)",
      "data:text/html;base64,PHNjcmlwdD4=",
      "DATA:text/html,x",
      "vbscript:msgbox(1)",
      "file:///etc/passwd",
      "ftp://example.org/file",
      "blob:https://example.org/uuid",
      "about:blank",
      "chrome://settings",
      "//evil.example",
      "//evil.example/path",
      "///evil",
      "/\\evil.example",
      "\\\\evil.example",
      "\\evil",
      "https://",
      "https:///path",
      "http://",
      "http://user:pass@example.org",
      "https://user@example.org",
      "mailto:",
      "tel:",
      "mailto: ",
      "example.org",
      "www.example.org",
      "about",
      "#top",
      "?x=1",
      "./a",
      "../a",
      "1http://example.org",
      "https ://example.org",
      "https://exa mple.org",
      "https://example.org/a b",
      "https://example.org/\u0000",
      "https://example.org/\u007f",
      "https://example.org/\u2028",
      "https://example.org/\u00a0x",
      "https://example.org/a%zz",
      "https://example.org/<script>",
      "/" + "a".repeat(LinkTargets.MAX_LENGTH),
      "https://" + "a".repeat(LinkTargets.MAX_LENGTH));

  @Test
  void allowedAddressesPass() {
    for (String href : ALLOWED) {
      assertThat(LinkTargets.problem(href)).as(href).isNull();
    }
  }

  @Test
  void everythingElseIsRefusedWithAMessage() {
    for (String href : REFUSED) {
      assertThat(LinkTargets.problem(href)).as("[%s]", href.replace("\u0000", "NUL")).isNotNull().isNotBlank();
    }
  }

  @Test
  void theMessageNamesWhatIsAllowed() {
    assertThat(LinkTargets.problem("javascript:alert(1)")).contains("https://").contains("mailto:").contains("tel:").contains("/");
    assertThat(LinkTargets.problem("//evil.example")).contains("//");
    assertThat(LinkTargets.problem("")).contains("empty");
  }

  @Test
  void theLengthLimitIsExactlyTwoThousandCharacters() {
    assertThat(LinkTargets.problem("/" + "a".repeat(1999))).isNull();
    assertThat(LinkTargets.problem("/" + "a".repeat(2000))).contains("2000");
  }
}
