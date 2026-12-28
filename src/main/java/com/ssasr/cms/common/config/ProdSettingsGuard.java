package com.ssasr.cms.common.config;

import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Refuses to start in the {@code prod} profile with unsafe settings (Requirement 11.1 and 11.4):
 * a JWT secret shorter than 32 bytes or the development default, a wildcard CORS origin, cookies that are not
 * Secure, or a BCrypt cost below 10.
 */
@Component
@Profile("prod")
public class ProdSettingsGuard {

  /** Prefix of the secret in {@code application-dev.yml}. Any secret that starts with it is a development default. */
  static final String DEV_SECRET_PREFIX = "development-only";

  static final int MIN_BCRYPT_STRENGTH = 10;

  public ProdSettingsGuard(SsasrProperties properties) {
    validate(properties);
  }

  static void validate(SsasrProperties properties) {
    String secret = properties.jwt().secret();
    if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
      throw new IllegalStateException("SSASR_JWT_SECRET must be set and at least 32 bytes long in the prod profile");
    }
    if (secret.startsWith(DEV_SECRET_PREFIX)) {
      throw new IllegalStateException("SSASR_JWT_SECRET is the development default; set a real secret in the prod profile");
    }
    if (!properties.security().secureCookies()) {
      throw new IllegalStateException("ssasr.security.secure-cookies must be true in the prod profile");
    }
    if (properties.security().bcryptStrength() < MIN_BCRYPT_STRENGTH) {
      throw new IllegalStateException("ssasr.security.bcrypt-strength must be at least " + MIN_BCRYPT_STRENGTH + " in the prod profile");
    }
    for (String origin : properties.allowedOrigins()) {
      if (origin.contains("*")) {
        throw new IllegalStateException("SSASR_ALLOWED_ORIGINS must list explicit origins, not a wildcard, in the prod profile");
      }
    }
  }
}
