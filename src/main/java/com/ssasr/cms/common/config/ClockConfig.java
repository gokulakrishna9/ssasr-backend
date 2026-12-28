package com.ssasr.cms.common.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

  /** All timestamps are UTC. Tests replace this bean with a fixed clock. */
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
