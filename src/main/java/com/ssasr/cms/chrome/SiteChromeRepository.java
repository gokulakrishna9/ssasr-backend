package com.ssasr.cms.chrome;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;

/** The two rows of {@code site_chrome}, by state ({@link SiteChrome#DRAFT} or {@link SiteChrome#PUBLISHED}). */
public interface SiteChromeRepository extends ReactiveCrudRepository<SiteChrome, String> {}
