package com.ssasr.cms.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The length rules for the new password are in {@link PasswordService#validate}, so the message names the limit. */
public record ChangePasswordRequest(
    @NotBlank @Size(max = 200) String currentPassword,
    @NotBlank @Size(max = 200) String newPassword) {}
