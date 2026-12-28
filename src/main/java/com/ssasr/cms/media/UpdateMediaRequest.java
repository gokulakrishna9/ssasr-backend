package com.ssasr.cms.media;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Replaces the descriptive fields; a missing or blank text is stored as empty. {@code version} is the one last read. */
public record UpdateMediaRequest(
    @NotNull Long version,
    @Size(max = 300) String altText,
    @Size(max = 500) String caption,
    @Size(max = 200) String credit,
    @Size(max = 500) String copyrightNote) {}
