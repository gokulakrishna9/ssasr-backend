package com.ssasr.cms.auth;

/**
 * Result of creating or changing a user. {@code temporaryPassword} is set only when a password was just
 * generated (new user, or reset). It is shown once and is not stored in readable form anywhere.
 */
public record UserChangeResponse(UserResponse user, String temporaryPassword) {}
