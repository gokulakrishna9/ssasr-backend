package com.ssasr.cms.page;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateTabRequest(
    @NotNull Long version,
    @NotBlank @Size(max = 100) String title,
    @NotBlank @Size(max = 60) @Pattern(regexp = PagePaths.WORD_PATTERN, message = "must be lower-case letters, digits and hyphens") String slug,
    @NotNull Boolean visible,
    @NotNull Boolean hasCodeContent,
    /** Browser title while the tab is selected (Requirement 17.8). Empty clears it; without it the stored one stays. */
    @Size(max = 200) String pageTitle) {}