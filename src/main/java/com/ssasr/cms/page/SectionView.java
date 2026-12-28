package com.ssasr.cms.page;

import com.ssasr.cms.common.time.Times;
import java.time.Instant;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** A section as the editor sees it, hidden ones included. {@code body} is the stored TipTap JSON. */
public record SectionView(
    long id,
    long tabId,
    Placement placement,
    int sortOrder,
    String heading,
    JsonNode body,
    boolean visible,
    long version,
    Instant updatedAt) {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  public static SectionView of(PageSection s) {
    return new SectionView(s.getId(), s.getTabId(), s.getPlacement(), s.getSortOrder(), s.getHeading(),
        parseBody(s.getBody()), s.isVisible(), s.getVersion(), Times.instant(s.getUpdatedAt()));
  }

  /** The stored text is valid JSON (the table checks it). */
  public static JsonNode parseBody(String stored) {
    return MAPPER.readTree(stored);
  }
}