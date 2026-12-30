package com.ssasr.cms.page;

import java.util.Set;

/**
 * The pages that show their built-in layout and text instead of their sections (Requirement 14). One list for the
 * migration V6, the seed and the check that refuses to switch off the interleaved pages. {@code web/src/cms/
 * builtInLayout.ts} holds the same two lists as the website's fallback while the backend does not answer;
 * {@code BuiltInLayoutListsTest} fails when they differ.
 */
public final class BuiltInLayout {

  /** Pages whose built-in layout an ADMIN may switch off once their sections are laid out. */
  public static final Set<String> PATHS = Set.of(
      "/members",
      "/current-research",
      "/biophoton/about/vision-and-mission",
      "/biophoton/about/history",
      "/biophoton/about/institutional-partners",
      "/biophoton/research/research-projects",
      "/biophoton/research/featured-research",
      "/biophoton/research/future-directions",
      "/biophoton/technology/upe",
      "/biophoton/technology/imaging",
      "/biophoton/facilities/upe-facility",
      "/biophoton/facilities/imaging",
      "/biophoton/facilities/molecular-biology",
      "/biophoton/translation/technology-pipeline",
      "/biophoton/translation/validation",
      "/biophoton/translation/industry-opportunities",
      "/biophoton/collaborate/academic",
      "/biophoton/collaborate/technology",
      "/biophoton/fund-research/funding-opportunities",
      "/biophoton/fund-research/equipment",
      "/biophoton/fund-research/sponsor-a-researcher",
      "/biophoton/fund-research/csr",
      "/biophoton/fund-research/philanthropy",
      "/biophoton/news-and-events/news",
      "/biophoton/news-and-events/events",
      "/biophoton/news-and-events/announcements");

  /** Pages whose text sits between code-driven parts: they always keep their built-in layout (owner, Q6). */
  public static final Set<String> INTERLEAVED = Set.of(
      "/",
      "/biophoton",
      "/biophoton/researchers/research-scholars",
      "/biophoton/researchers/directory");

  private BuiltInLayout() {}

  /** True for a page that starts with its built-in layout: both lists. */
  public static boolean startsBuiltIn(String path) {
    return PATHS.contains(path) || INTERLEAVED.contains(path);
  }

  public static boolean isInterleaved(String path) {
    return INTERLEAVED.contains(path);
  }
}
