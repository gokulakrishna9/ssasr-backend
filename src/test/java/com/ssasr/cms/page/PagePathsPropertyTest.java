package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Feature: ssasr-backend, Property 8: A path is accepted exactly when it matches the allowed pattern and length.
 * Validates: Requirements 6.3
 *
 * <p>The pattern is written here once more as one regular expression, independent of the segment loop in
 * {@link PagePaths}: {@code /} or one or more {@code /segment} of lower-case letters, digits and hyphens, at most 200
 * characters. Tab slugs: one segment without the slash, at most 60 characters.
 */
class PagePathsPropertyTest {
  private static final Pattern PATH = Pattern.compile("/|(/[a-z0-9-]+)+");
  private static final Pattern SLUG = Pattern.compile("[a-z0-9-]+");

  /** Characters that are allowed, the separator, and characters that must be refused. */
  private static final String ALPHABET = "abcxyz0189-/" + "/" + "ABZ_. %?#\\\t\u00e9\u0131\u212a";

  @Provide
  Arbitrary<String> anyText() {
    return Arbitraries.strings().withChars(ALPHABET.toCharArray()).ofMaxLength(230);
  }

  /** Well-formed paths with lengths around the 200-character limit, so both sides of it are tried. */
  @Provide
  Arbitrary<String> nearTheLimit() {
    Arbitrary<String> segment = Arbitraries.strings().withChars("abc019-".toCharArray()).ofMinLength(1).ofMaxLength(40);
    return Combinators.combine(segment.list().ofMinSize(1).ofMaxSize(12), Arbitraries.integers().between(190, 215))
        .as((segments, target) -> {
          StringBuilder path = new StringBuilder();
          int i = 0;
          while (path.length() < target) {
            path.append('/').append(segments.get(i++ % segments.size()));
          }
          return path.substring(0, Math.min(path.length(), target)).replaceAll("/+$", "");
        });
  }

  @Property(tries = 2000)
  void aPathIsAcceptedExactlyWhenItMatchesThePatternAndLength(@ForAll("anyText") String path) {
    assertThat(PagePaths.isValidPath(path)).isEqualTo(expectedPath(path));
  }

  @Property(tries = 1000)
  void theLengthLimitIsExact(@ForAll("nearTheLimit") String path) {
    assertThat(PagePaths.isValidPath(path)).isEqualTo(expectedPath(path));
  }

  @Property(tries = 2000)
  void aSlugIsAcceptedExactlyWhenItMatchesThePatternAndLength(@ForAll("anyText") String slug) {
    boolean expected = slug.length() <= PagePaths.MAX_SLUG && SLUG.matcher(slug).matches();
    assertThat(PagePaths.isValidSlug(slug)).isEqualTo(expected);
  }

  /** Whatever the title, the slug made from it is a valid slug. */
  @Property(tries = 1000)
  void slugifyAlwaysGivesAValidSlug(@ForAll("anyText") String title) {
    assertThat(PagePaths.isValidSlug(PagePaths.slugify(title))).isTrue();
  }

  private static boolean expectedPath(String path) {
    return path.length() <= PagePaths.MAX_PATH && PATH.matcher(path).matches();
  }
}
