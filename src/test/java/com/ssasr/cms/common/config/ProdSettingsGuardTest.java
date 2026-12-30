package com.ssasr.cms.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class ProdSettingsGuardTest {

  private static final String STRONG = "a-real-secret-that-is-longer-than-32-bytes-1234567890";

  private static SsasrProperties props(String secret, List<String> origins) {
    return props(secret, origins, true, 12);
  }

  private static SsasrProperties props(String secret, List<String> origins, boolean secureCookies, int bcrypt) {
    return new SsasrProperties(
        new SsasrProperties.Jwt(secret, null, null), "./data/images", origins, List.of(),
        new SsasrProperties.Login(5, 15), new SsasrProperties.Seed(false),
        new SsasrProperties.BootstrapAdmin(null, null), new SsasrProperties.Security(true, secureCookies, bcrypt), new SsasrProperties.Web(null));
  }

  @Test
  void acceptsAStrongSecretAndNoOtherOrigin() {
    assertThatCode(() -> ProdSettingsGuard.validate(props(STRONG, List.of()))).doesNotThrowAnyException();
    // An empty SSASR_ALLOWED_ORIGINS binds to an empty string; that is no origin either.
    assertThatCode(() -> ProdSettingsGuard.validate(props(STRONG, List.of("")))).doesNotThrowAnyException();
  }

  /** Spec ssasr-single-image-and-layout, Requirement 4.6: one origin, so no cross-origin access at all in prod. */
  @Test
  void rejectsAnyAllowedOrigin() {
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props(STRONG, List.of("https://ssasr.org"))))
        .hasMessageContaining("must be empty");
  }

  @Test
  void rejectsAMissingSecret() {
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props(null, List.of()))).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props("", List.of()))).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void rejectsASecretShorterThan32Bytes() {
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props("x".repeat(31), List.of())))
        .hasMessageContaining("32 bytes");
    assertThatCode(() -> ProdSettingsGuard.validate(props("x".repeat(32), List.of()))).doesNotThrowAnyException();
  }

  @Test
  void countsBytesNotCharacters() {
    // 16 two-byte characters are 32 bytes; 15 are 30.
    assertThatCode(() -> ProdSettingsGuard.validate(props("\u00e9".repeat(16), List.of()))).doesNotThrowAnyException();
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props("\u00e9".repeat(15), List.of()))).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void rejectsTheDevelopmentDefault() {
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props("development-only-secret-not-for-production-0123456789", List.of())))
        .hasMessageContaining("development default");
  }

  @Test
  void rejectsCookiesThatAreNotSecure() {
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props(STRONG, List.of(), false, 12))).hasMessageContaining("secure-cookies");
  }

  @Test
  void rejectsAWeakBcryptCost() {
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props(STRONG, List.of(), true, 9))).hasMessageContaining("bcrypt-strength");
    assertThatCode(() -> ProdSettingsGuard.validate(props(STRONG, List.of(), true, 10))).doesNotThrowAnyException();
  }

  @Test
  void rejectsAWildcardOrigin() {
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props(STRONG, List.of("https://ssasr.org", "*"))))
        .hasMessageContaining("must be empty");
    assertThatThrownBy(() -> ProdSettingsGuard.validate(props(STRONG, List.of("https://*.example.org"))))
        .hasMessageContaining("must be empty");
  }

  // ---- the guard is wired into the application context only in the prod profile ----

  @Configuration
  @EnableConfigurationProperties(SsasrProperties.class)
  @Import(ProdSettingsGuard.class)
  static class GuardConfig {}

  private ApplicationContextRunner runner(String profile) {
    return new ApplicationContextRunner()
        .withUserConfiguration(GuardConfig.class)
        .withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles(profile));
  }

  @Test
  void prodProfileFailsToStartWithAWeakSecret() {
    runner("prod").withPropertyValues("ssasr.jwt.secret=short").run(ctx -> assertThat(ctx).hasFailed());
  }

  @Test
  void prodProfileFailsToStartWithTheDevelopmentSecret() {
    runner("prod")
        .withPropertyValues("ssasr.jwt.secret=development-only-secret-not-for-production-0123456789")
        .run(ctx -> assertThat(ctx).hasFailed());
  }

  @Test
  void prodProfileStartsWithAStrongSecret() {
    runner("prod").withPropertyValues("ssasr.jwt.secret=" + STRONG).run(ctx -> assertThat(ctx).hasNotFailed());
  }

  @Test
  void devProfileDoesNotApplyTheGuard() {
    runner("dev").withPropertyValues("ssasr.jwt.secret=short").run(ctx -> assertThat(ctx).hasNotFailed());
  }
}
