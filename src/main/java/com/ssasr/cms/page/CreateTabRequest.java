package com.ssasr.cms.page;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** {@code slug} defaults to one made from the title. */
public record CreateTabRequest(
    @NotBlank @Size(max = 100) String title,
    @Size(max = 60) @Pattern(regexp = PagePaths.WORD_PATTERN, message = "must be lower-case letters, digits and hyphens") String slug,
    Boolean visible,
    Boolean hasCodeContent) {}