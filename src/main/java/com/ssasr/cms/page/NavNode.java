package com.ssasr.cms.page;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** One menu entry. {@code linkTarget} is present only for a LINK. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NavNode(String path, String label, PageKind kind, String linkTarget, List<NavNode> children) {}