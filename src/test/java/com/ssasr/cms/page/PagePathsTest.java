package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/** Requirement 6.3: the path rules, and the slug and link rules next to them. */
class PagePathsTest {
  @ParameterizedTest
  @ValueSource(strings = {"/", "/about", "/biophoton/about/history", "/a1/b-2/c", "/2024", "/a--b-c"})
  void acceptsPaths(String path) {
    assertThat(PagePaths.isValidPath(path)).as(path).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "about", "/About", "/a/", "//a", "/a//b", "/a b", "/a_b", "/a.b", "/ä", "/a?x=1", "/a#b", "/a/../b", "/_link/1", "\\a"})
  void rejectsPaths(String path) {
    assertThat(PagePaths.isValidPath(path)).as(path).isFalse();
  }

  @Test
  void rejectsNullAndTooLongPaths() {
    assertThat(PagePaths.isValidPath(null)).isFalse();
    assertThat(PagePaths.isValidPath("/" + "a".repeat(199))).isTrue(); // 200 characters
    assertThat(PagePaths.isValidPath("/" + "a".repeat(200))).isFalse(); // 201
  }

  @ParameterizedTest
  @ValueSource(strings = {"main", "a", "tab-2", "2024", "history-of-the-lab", "-a-"})
  void acceptsSlugs(String slug) {
    assertThat(PagePaths.isValidSlug(slug)).as(slug).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "Main", "a b", "a_b", "a/b", "é"})
  void rejectsSlugs(String slug) {
    assertThat(PagePaths.isValidSlug(slug)).as(slug).isFalse();
  }

  @Test
  void slugsAreAtMost60Characters() {
    assertThat(PagePaths.isValidSlug("a".repeat(60))).isTrue();
    assertThat(PagePaths.isValidSlug("a".repeat(61))).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"/about", "/", "https://example.org", "http://example.org/a?b=c", "https://example.org:8443/x"})
  void acceptsLinkTargets(String target) {
    assertThat(PagePaths.isValidLinkTarget(target)).as(target).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "javascript:alert(1)", "data:text/html,x", "ftp://example.org", "//example.org", "https://user:pw@example.org",
      "https://", "https://exa mple.org", "https://example.org\\@evil.test", "mailto:a@example.org", "About"})
  void rejectsLinkTargets(String target) {
    assertThat(PagePaths.isValidLinkTarget(target)).as(target).isFalse();
  }

  @Test
  void makesSlugsFromTitles() {
    assertThat(PagePaths.slugify("Our History!")).isEqualTo("our-history");
    assertThat(PagePaths.slugify("  Résumé & Notes  ")).isEqualTo("resume-notes");
    assertThat(PagePaths.slugify("!!!")).isEqualTo("tab");
    assertThat(PagePaths.slugify(null)).isEqualTo("tab");
    assertThat(PagePaths.slugify("a".repeat(100))).hasSize(60);
    assertThat(PagePaths.isValidSlug(PagePaths.slugify("x ".repeat(60)))).isTrue();
  }
}