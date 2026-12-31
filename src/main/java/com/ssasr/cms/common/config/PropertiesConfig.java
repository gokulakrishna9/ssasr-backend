package com.ssasr.cms.common.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers {@link SsasrProperties}. Explicit (not a scan) so that web-layer tests can import it. */
@Configuration
@EnableConfigurationProperties({SsasrProperties.class, com.ssasr.cms.media.MediaLimits.class})
public class PropertiesConfig {}
