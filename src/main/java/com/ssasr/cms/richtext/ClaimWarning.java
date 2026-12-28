package com.ssasr.cms.richtext;

/**
 * A Claim_List term found in visitor text. {@code field} is {@code title}, {@code heading} or {@code body};
 * {@code sectionId} is null for the page title. The save is not blocked (Requirement 6.8): the editor sees the
 * warning, and publishing needs {@code acknowledgeClaims=true}.
 */
public record ClaimWarning(String term, String field, Long sectionId) {}
