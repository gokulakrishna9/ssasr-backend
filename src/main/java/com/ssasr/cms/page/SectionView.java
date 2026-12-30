package com.ssasr.cms.page;

import com.ssasr.cms.common.time.Times;
import java.time.Instant;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A section as the editor sees it, hidden ones included. A TEXT section has {@code body}, the stored TipTap JSON; a
 * COMPONENT section has {@code component}, its type and stored configuration (layout spec, Requirement 11).
 */
public record SectionView(
    long id,
    long tabId,
    Placement placement,
    int sortOrder,
    SectionKind kind,
    String heading,
    JsonNode body,
    ComponentView component,
    boolean visible,
    SectionLayout layout,
    long version,
    Instant updatedAt) {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  /** The type and configuration of a component section. */
  public record ComponentView(String type, JsonNode config) {}

  public static SectionView of(PageSection s) {
    boolean component = s.getKind() == SectionKind.COMPONENT;
    return new SectionView(s.getId(), s.getTabId(), s.getPlacement(), s.getSortOrder(), s.getKind(), s.getHeading(),
        component ? null : parseBody(s.getBody()),
        component ? new ComponentView(s.getComponentType(), parseBody(s.getComponentConfig())) : null,
        s.isVisible(), SectionLayout.of(s), s.getVersion(), Times.instant(s.getUpdatedAt()));
  }

  /** The stored text is valid JSON (the table checks it). */
  public static JsonNode parseBody(String stored) {
    return MAPPER.readTree(stored);
  }
}
