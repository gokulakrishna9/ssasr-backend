package com.ssasr.cms.auth;

import com.ssasr.cms.common.time.Times;
import java.time.Instant;

/** A user as the admin screens see it. Never includes the password hash. */
public record UserResponse(
    Long id,
    String email,
    String displayName,
    Role role,
    boolean active,
    boolean mustChangePassword,
    Instant lockedUntil,
    Instant createdAt) {

  public static UserResponse of(AppUser user) {
    return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole(), user.isActive(),
        user.isMustChangePassword(), Times.instant(user.getLockedUntil()), Times.instant(user.getCreatedAt()));
  }
}
