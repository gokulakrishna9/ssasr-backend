package com.ssasr.cms.chrome;

import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

/** Saves the draft of the header and footer: the whole content, with the {@code version} the Editor read. */
public record SaveSiteChromeRequest(@NotNull Long version, @NotNull JsonNode content) {}
