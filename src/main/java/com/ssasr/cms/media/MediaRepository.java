package com.ssasr.cms.media;

import java.util.Collection;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface MediaRepository extends ReactiveCrudRepository<Media, Long> {

  Mono<Media> findByFileName(String fileName);

  /** One query for all images a section body refers to. */
  Flux<Media> findByIdIn(Collection<Long> ids);
}
