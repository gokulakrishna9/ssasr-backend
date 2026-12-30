package com.ssasr.cms.page;

import java.util.Optional;

/**
 * The two-level menu (layout spec, Requirement 17.1 and 17.2) as a pure decision, so a property test can drive it with
 * any sequence of creates and moves. {@link PageService} looks the facts up and asks here.
 */
public final class DepthRule {

  private DepthRule() {}

  /**
   * Why a page may not get {@code parent}, or empty when it may.
   *
   * @param kind the page's kind
   * @param parentTitle the title of the new parent, or null for the top level
   * @param parentIsTopLevel the new parent has no parent itself
   * @param pageHasChildren the page has sub-pages (false for a page being created)
   */
  public static Optional<String> refusal(PageKind kind, String parentTitle, boolean parentIsTopLevel, boolean pageHasChildren) {
    if (parentTitle == null) {
      return Optional.empty();
    }
    if (kind == PageKind.GROUP) {
      return Optional.of("a menu group is a header item and cannot be placed below another page");
    }
    if (!parentIsTopLevel) {
      return Optional.of("Sub-menus are tabs: add a tab to " + parentTitle + " instead.");
    }
    if (pageHasChildren) {
      return Optional.of("Sub-menus are tabs: a page with sub-pages cannot be placed below another page.");
    }
    return Optional.empty();
  }
}
