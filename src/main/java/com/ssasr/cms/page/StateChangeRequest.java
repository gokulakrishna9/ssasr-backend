package com.ssasr.cms.page;

/**
 * The optional body of publish, unpublish, archive and restore. {@code version}, when sent, must match the stored
 * page. {@code acknowledgeClaims} confirms that the Claim_List terms of the page have been reviewed.
 */
public record StateChangeRequest(Long version, Boolean acknowledgeClaims) {}