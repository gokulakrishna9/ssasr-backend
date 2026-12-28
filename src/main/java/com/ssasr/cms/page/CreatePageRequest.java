package com.ssasr.cms.page;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * {@code kind} defaults to CONTENT. CONTENT and GROUP need a {@code path}; a LINK needs a {@code linkTarget} and
 * gets its path from the server. {@code menuLabel} defaults to the title.
 */
public record CreatePageRequest(
    @NotNull Site site,
    PageKind kind,
    @Size(max = 200) String path,
    @Size(max = 200) String linkTarget,
    Long parentId,
    @NotBlank @Size(max = 200) String title,
    @Size(max = 200) String menuLabel,
    Boolean showInMenu,
    Integer sortOrder,
    @Size(max = 300) String metaDescription) {}