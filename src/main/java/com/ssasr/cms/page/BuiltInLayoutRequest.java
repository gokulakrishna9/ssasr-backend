package com.ssasr.cms.page;

import jakarta.validation.constraints.NotNull;

/** {@code enabled = false} lets the page be drawn from its sections. {@code version} is the one last read. */
public record BuiltInLayoutRequest(@NotNull Long version, @NotNull Boolean enabled) {}
