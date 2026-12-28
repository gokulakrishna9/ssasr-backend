package com.ssasr.cms.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.annotation.Configuration;

/** The defaults in application.yml bind to SsasrProperties as documented. */
class SsasrPropertiesTest {

  @Configuration
  @EnableConfigurationProperties(SsasrProperties.class)
  static class Config {}

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
      .withUserConfiguration(Config.class)
      .withInitializer(new ConfigDataApplicationContextInitializer());

  @Test
  void defaultsFromApplicationYml() {
    runner.run(ctx -> {
      SsasrProperties p = ctx.getBean(SsasrProperties.class);
      assertThat(p.jwt().accessTtl()).isEqualTo(Duration.ofMinutes(15));
      assertThat(p.jwt().refreshTtl()).isEqualTo(Duration.ofDays(7));
      assertThat(p.login().maxFailures()).isEqualTo(5);
      assertThat(p.login().lockMinutes()).isEqualTo(15);
      assertThat(p.seed().enabled()).isFalse();
      assertThat(p.security().hsts()).isFalse();
      assertThat(p.security().secureCookies()).isTrue();
      assertThat(p.security().bcryptStrength()).isEqualTo(12);
      assertThat(p.allowedOrigins()).isEmpty();
      assertThat(p.bootstrapAdmin().configured()).isFalse();
      assertThat(p.claimTerms()).as("the Claim_List of the requirements, in this order").containsExactly(
          "diagnostic", "clinical", "commercial", "validated", "patent", "breakthrough", "revolutionary",
          "AI-powered", "non-invasive", "early detection", "investor return", "guaranteed");
    });
  }

  @Test
  void environmentVariablesOverrideTheDefaults() {
    runner.withPropertyValues(
        "ssasr.allowed-origins=https://a.example,https://b.example",
        "ssasr.bootstrap-admin.email=owner@example.org",
        "ssasr.bootstrap-admin.password=a-long-first-password",
        "ssasr.login.max-failures=3").run(ctx -> {
      SsasrProperties p = ctx.getBean(SsasrProperties.class);
      assertThat(p.allowedOrigins()).containsExactly("https://a.example", "https://b.example");
      assertThat(p.bootstrapAdmin().configured()).isTrue();
      assertThat(p.login().maxFailures()).isEqualTo(3);
    });
  }

  @Test
  void invalidBcryptStrengthIsRejected() {
    runner.withPropertyValues("ssasr.security.bcrypt-strength=3").run(ctx -> assertThat(ctx).hasFailed());
  }

  @Test
  void invalidLoginSettingsAreRejected() {
    runner.withPropertyValues("ssasr.login.max-failures=0").run(ctx -> assertThat(ctx).hasFailed());
  }
}
