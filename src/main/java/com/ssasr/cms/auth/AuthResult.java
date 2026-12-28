package com.ssasr.cms.auth;

import java.time.Duration;

/** What the auth service returns: the JSON body, and the refresh token for the cookie. */
public record AuthResult(LoginResponse response, String refreshToken, Duration refreshMaxAge) {}
