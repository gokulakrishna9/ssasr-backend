package com.ssasr.cms.page;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Replaces the page's editable fields. The kind and the state do not change here. {@code version} is the one last read. */
public record UpdatePageRequest(
    @NotNull Long version,
    @NotNull Site site,
    @Size(max = 200) String path,
    @Size(max = 200) String linkTarget,
    Long parentId,
    @NotBlank @Size(max = 200) String title,
    @NotBlank @Size(max = 200) String menuLabel,
    @NotNull Boolean showInMenu,
    @NotNull Integer sortOrder,
    @Size(max = 300) String metaDescription,
    /** The look of the tab bar; without it the stored style stays. */
    TabStyle tabStyle) {}