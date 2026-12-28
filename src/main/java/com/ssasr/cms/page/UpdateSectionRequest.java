package com.ssasr.cms.page;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/** Replaces heading, body and visibility. A different {@code placement} moves the section to the end of that placement. */
public record UpdateSectionRequest(
    @NotNull Long version,
    Placement placement,
    @Size(max = 200) String heading,
    @NotNull JsonNode body,
    @NotNull Boolean visible) {}