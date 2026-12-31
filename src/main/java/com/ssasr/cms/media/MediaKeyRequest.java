package com.ssasr.cms.media;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * The key a file is found by (layout spec, Requirement 12.8): lower-case letters, digits and hyphens, at most 60, or
 * null to remove it. {@code version} is the one last read.
 */
public record MediaKeyRequest(
    @NotNull Long version,
    @Pattern(regexp = "[a-z0-9-]{1,60}", message = "must be 1 to 60 lower-case letters, digits or hyphens") String key) {}
