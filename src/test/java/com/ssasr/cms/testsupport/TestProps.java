package com.ssasr.cms.testsupport;

import com.ssasr.cms.common.config.SsasrProperties;
import java.time.Duration;
import java.util.List;

/** Settings objects for unit tests that do not start Spring. */
public final class TestProps {

  public static final String SECRET = "unit-test-secret-0123456789-abcdefghijklmnop";

  private TestProps() {}

  public static SsasrProperties defaults() {
    return with(SECRET, 4, null, null);
  }

  /** Defaults with the website served from {@code webDir}. */
  public static SsasrProperties withWebDir(String webDir) {
    SsasrProperties d = defaults();
    return new SsasrProperties(d.jwt(), d.imageDir(), d.allowedOrigins(), d.claimTerms(), d.login(), d.seed(),
        d.bootstrapAdmin(), d.security(), new SsasrProperties.Web(webDir));
  }

  public static SsasrProperties with(String secret, int bcryptStrength, String bootstrapEmail, String bootstrapPassword) {
    return new SsasrProperties(
        new SsasrProperties.Jwt(secret, Duration.ofMinutes(15), Duration.ofDays(7)),
        "./data/images", List.of(), List.of(),
        new SsasrProperties.Login(5, 15), new SsasrProperties.Seed(false),
        new SsasrProperties.BootstrapAdmin(bootstrapEmail, bootstrapPassword),
        new SsasrProperties.Security(false, true, bcryptStrength),
        new SsasrProperties.Web(null));
  }
}
