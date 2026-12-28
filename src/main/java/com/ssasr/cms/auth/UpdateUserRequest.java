package com.ssasr.cms.auth;

import jakarta.validation.constraints.Size;

/** Every field is optional; at least one must be present. */
public record UpdateUserRequest(
    @Size(min = 1, max = 100) String displayName,
    Role role,
    Boolean active,
    /** True: generate a new temporary password, force a change at the next login, end all sessions. */
    Boolean resetPassword) {

  public boolean isEmpty() {
    return displayName == null && role == null && active == null && resetPassword == null;
  }
}
