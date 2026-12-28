package com.ssasr.cms.auth;

/**
 * Body of the login, refresh and change-password responses. The refresh token is not here: it travels in an
 * HttpOnly cookie. {@code expiresIn} is the access-token lifetime in seconds.
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn, boolean mustChangePassword, UserSummary user) {}
