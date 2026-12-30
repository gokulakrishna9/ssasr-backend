package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The website keeps the same two lists as its fallback while the backend does not answer (Requirement 14.2). Reading
 * the file needs no Node, so mvn verify still does not depend on a website build.
 */
class BuiltInLayoutListsTest {

  private static final Path FILE = Path.of("web", "src", "cms", "builtInLayout.ts");

  private static Set<String> listIn(String source, String name) {
    Matcher block = Pattern.compile("export const " + name + "[^=]*=\\s*new Set\\(\\[(.*?)\\]\\)", Pattern.DOTALL).matcher(source);
    assertThat(block.find()).as(name + " in " + FILE).isTrue();
    Set<String> paths = new LinkedHashSet<>();
    Matcher path = Pattern.compile("'([^']*)'").matcher(block.group(1));
    while (path.find()) {
      paths.add(path.group(1));
    }
    return paths;
  }

  /**
   * The website lists a former sub-page by its Tab (Requirement 17.5): `/biophoton/about/history` is
   * `/biophoton/about?tab=history`. The backend keeps the old paths, which the conversion reads as `legacy_path`.
   */
  private static Set<String> websiteKeys(Set<String> paths) {
    Set<String> keys = new LinkedHashSet<>();
    for (String path : paths) {
      int cut = path.lastIndexOf('/');
      boolean subPage = path.startsWith("/biophoton/") && path.chars().filter(c -> c == '/').count() == 3;
      keys.add(subPage ? path.substring(0, cut) + "?tab=" + path.substring(cut + 1) : path);
    }
    return keys;
  }
  @Test
  void theWebsiteAndTheBackendListTheSamePages() throws Exception {
    String source = Files.readString(FILE, StandardCharsets.UTF_8);
    assertThat(listIn(source, "builtInLayoutPaths")).containsExactlyInAnyOrderElementsOf(websiteKeys(BuiltInLayout.PATHS));
    assertThat(listIn(source, "interleavedPaths")).containsExactlyInAnyOrderElementsOf(websiteKeys(BuiltInLayout.INTERLEAVED));
  }

  @Test
  void theListsAreDisjointAndHoldValidPaths() {
    assertThat(BuiltInLayout.PATHS).doesNotContainAnyElementsOf(BuiltInLayout.INTERLEAVED).hasSize(26);
    assertThat(BuiltInLayout.INTERLEAVED).hasSize(4);
    for (String path : BuiltInLayout.PATHS) {
      assertThat(PagePaths.isValidPath(path)).as(path).isTrue();
    }
  }
}
