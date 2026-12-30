package com.ssasr.cms.page;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * What a Visitor gets for a path. It has no version, no author, no state, no hidden tab or section and no
 * {@code link_target} (Requirement 5.4). {@code redirectTo} is present only for a GROUP.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PublicPage(
    long id,
    String path,
    PageKind kind,
    String title,
    String metaDescription,
    String redirectTo,
    /** The look of the tab bar (Requirement 8.3). */
    TabStyle tabStyle,
    /** The page shows its built-in layout and text, not these sections (Requirement 14.2). */
    boolean builtInLayout,
    List<PublicTab> tabs) {

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record PublicTab(String slug, String title, boolean hasCodeContent,
      /** The browser title while the tab is selected (Requirement 17.8); null for tabs that were never a page. */
      String pageTitle,
      /** The tab shows the built-in layout of the sub-page it was made from (Requirement 17.10). */
      boolean builtInLayout,
      List<PublicSection> sections) {}

  /**
   * {@code placement} tells the Frontend whether the section goes before or after the code-driven parts of its tab.
   * A text section has {@code body}; a component section has {@code kind: COMPONENT} and {@code component} instead
   * (layout spec, Requirement 11), so the answer for text sections is the same as before components existed.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record PublicSection(long id, Placement placement, String heading, JsonNode body,
      /** Left out when it is the default layout (Requirement 8.6). */
      SectionLayout layout,
      /** COMPONENT for a component section; left out for text. */
      SectionKind kind,
      PublicComponent component) {}

  /** A component as a Visitor gets it: its type and the configuration after {@code PublicComponentAssembler}. */
  public record PublicComponent(String type, JsonNode config) {}
}