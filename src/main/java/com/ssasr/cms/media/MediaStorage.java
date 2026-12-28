package com.ssasr.cms.media;

import org.springframework.core.io.Resource;
import reactor.core.publisher.Mono;

/** Where image files live. The database holds the metadata; this holds the bytes. */
public interface MediaStorage {

  /** Stores the bytes under {@code fileName}. Fails when a file of that name exists. */
  Mono<Void> save(String fileName, byte[] content);

  /** The stored file, or empty when there is none. */
  Mono<Resource> open(String fileName);

  /** Removes the file. Succeeds when there is none. */
  Mono<Void> delete(String fileName);
}
