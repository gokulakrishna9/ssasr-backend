package com.ssasr.cms.media;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** ADMIN decision whether visitors may see the image. {@code version} is the one last read. */
public record CopyrightRequest(@NotNull Long version, @NotNull Boolean cleared, @Size(max = 500) String note) {}
