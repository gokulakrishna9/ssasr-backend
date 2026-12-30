package com.ssasr.cms.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Every setting that differs between environments. Values come from environment variables
 * (see {@code application.yml}) and never from source control.
 */
@Validated
@ConfigurationProperties("ssasr")
public record SsasrProperties(
    @Valid @DefaultValue Jwt jwt,
    /** Directory for uploaded images (SSASR_IMAGE_DIR). */
    @DefaultValue("./data/images") String imageDir,
    /** Origins allowed to call the API from a browser (SSASR_ALLOWED_ORIGINS). Empty means same origin only. */
    @DefaultValue List<String> allowedOrigins,
    /** Terms that need documented evidence before they appear in visitor text. */
    @DefaultValue List<String> claimTerms,
    @Valid @DefaultValue Login login,
    @DefaultValue Seed seed,
    @DefaultValue BootstrapAdmin bootstrapAdmin,
    @Valid @DefaultValue Security security,
    @DefaultValue Web web) {

  /** The website build (web/dist) that the backend serves. */
  public record Web(
      /** Directory of the website build (SSASR_WEB_DIR). Empty: the backend serves the API only. */
      String dir) {}

  public record Jwt(
      /** Signing secret for access tokens (SSASR_JWT_SECRET). At least 32 bytes. */
      String secret,
      @DefaultValue("15m") Duration accessTtl,
      @DefaultValue("7d") Duration refreshTtl) {}

  public record Login(
      @DefaultValue("5") @Min(1) int maxFailures,
      @DefaultValue("15") @Min(1) int lockMinutes) {}

  public record Seed(@DefaultValue("false") boolean enabled) {}

  public record BootstrapAdmin(String email, String password) {
    public boolean configured() {
      return email != null && !email.isBlank() && password != null && !password.isBlank();
    }
  }

  public record Security(
      /** Send Strict-Transport-Security. On in the prod profile; the site is served over HTTPS by nginx. */
      @DefaultValue("false") boolean hsts,
      /** Mark the refresh-token cookie Secure. Only the dev profile (plain http on localhost) turns this off. */
      @DefaultValue("true") boolean secureCookies,
      /** BCrypt cost. 12 in production; tests use a low value to stay fast. */
      @DefaultValue("12") @Min(4) @Max(31) int bcryptStrength) {}
}
