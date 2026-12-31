package com.ssasr.cms.media;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A cleared file found by its key, for Visitors (layout spec, Requirement 12.8): its public address, its title, and
 * its poster's address when the poster is cleared too.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PublicMediaByKey(long id, MediaKind kind, String src, String title, String poster) {}
