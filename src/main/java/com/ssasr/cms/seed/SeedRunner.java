package com.ssasr.cms.seed;

import com.ssasr.cms.common.config.SsasrProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Runs the seed at start-up when {@code SSASR_SEED=true} (default {@code false}), after Flyway and after the first
 * ADMIN has been created. A failure stops the application, so a broken seed is noticed at once. It is safe to leave
 * the variable set: pages and images that exist are skipped (see {@link SeedService}).
 */
@Component
@Order(2)
public class SeedRunner implements ApplicationRunner {
  private static final Logger LOG = LoggerFactory.getLogger(SeedRunner.class);

  private final SeedService seed;
  private final boolean enabled;

  public SeedRunner(SeedService seed, SsasrProperties properties) {
    this.seed = seed;
    this.enabled = properties.seed().enabled();
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!enabled) {
      return;
    }
    LOG.info("SSASR_SEED is true: loading the seed");
    seed.run().block();
  }
}