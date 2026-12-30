package com.ssasr.cms.page;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * {@code placement} defaults to TOP, {@code visible} to true and {@code layout} to today's look. A text section sends
 * {@code body} (a TipTap document); a component section sends {@code component} instead (layout spec, Requirement
 * 11). Exactly one of the two.
 */
public record CreateSectionRequest(Placement placement, @Size(max = 200) String heading, JsonNode body,
    @Valid ComponentRequest component, Boolean visible, @Valid SectionLayout layout) {}
