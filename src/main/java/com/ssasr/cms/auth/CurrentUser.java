package com.ssasr.cms.auth;

import org.springframework.security.oauth2.jwt.Jwt;

/** The signed-in user, read from the access token. Controllers pass {@code id} to services for audit and ownership. */
public record CurrentUser(long id, Role role) {

  public static CurrentUser of(Jwt jwt) {
    return new CurrentUser(Long.parseLong(jwt.getSubject()), Role.valueOf(jwt.getClaimAsString(JwtService.ROLE_CLAIM)));
  }
}
