package com.ssasr.cms.page;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/** {@code placement} defaults to TOP and {@code visible} to true. {@code body} is a TipTap document. */
public record CreateSectionRequest(Placement placement, @Size(max = 200) String heading, @NotNull JsonNode body, Boolean visible) {}