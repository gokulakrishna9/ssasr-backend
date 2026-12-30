package com.ssasr.cms.page;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * Replaces heading, content and visibility. A text section sends {@code body}; a component section sends
 * {@code component.config} (layout spec, Requirement 11). Sending the other one is refused: the kind of a section
 * does not change. A different {@code placement} moves the section to the end of that placement. {@code layout}
 * replaces the layout; without it the stored layout stays (clients from before the layout editor).
 */
public record UpdateSectionRequest(
    @NotNull Long version,
    Placement placement,
    @Size(max = 200) String heading,
    JsonNode body,
    @Valid ComponentRequest component,
    @NotNull Boolean visible,
    @Valid SectionLayout layout) {}
