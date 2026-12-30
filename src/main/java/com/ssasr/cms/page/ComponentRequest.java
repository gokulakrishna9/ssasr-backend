package com.ssasr.cms.page;

import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * The component of a section (layout spec, Requirement 11): a registered type and its configuration. On update the
 * type may be left out; when given, it must be the section's type, because the kind and type of a section are fixed.
 */
public record ComponentRequest(@Size(max = 40) String type, JsonNode config) {}
