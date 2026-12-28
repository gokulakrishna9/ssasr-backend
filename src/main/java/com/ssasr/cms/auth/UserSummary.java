package com.ssasr.cms.auth;

/** The signed-in user as the login response shows it. */
public record UserSummary(Long id, String email, String displayName, Role role) {

  public static UserSummary of(AppUser user) {
    return new UserSummary(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole());
  }
}
