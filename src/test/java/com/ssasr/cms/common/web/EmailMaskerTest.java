package com.ssasr.cms.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailMaskerTest {

  @Test
  void masksTheLocalPartAndKeepsTheDomain() {
    assertThat(EmailMasker.mask("alice@example.org")).isEqualTo("a***@example.org");
    assertThat(EmailMasker.mask("x@y.z")).isEqualTo("x***@y.z");
  }

  @Test
  void neverReturnsTheOriginalLocalPart() {
    assertThat(EmailMasker.mask("secretname@example.org")).doesNotContain("secretname");
  }

  @Test
  void handlesMissingAndMalformedInput() {
    assertThat(EmailMasker.mask(null)).isEmpty();
    assertThat(EmailMasker.mask("  ")).isEmpty();
    assertThat(EmailMasker.mask("no-at-sign")).isEqualTo("***");
    assertThat(EmailMasker.mask("@nolocal.org")).isEqualTo("***");
  }
}
