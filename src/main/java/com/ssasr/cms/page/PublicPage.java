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
    List<PublicTab> tabs) {

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record PublicTab(String slug, String title, boolean hasCodeContent, List<PublicSection> sections) {}

  /** {@code placement} tells the Frontend whether the section goes before or after the code-driven parts of its tab. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record PublicSection(long id, Placement placement, String heading, JsonNode body) {}
}