package com.ssasr.cms.media;

import org.springframework.core.io.Resource;
import org.springframework.core.io.buffer.DataBuffer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Where media files (images, videos, documents) live. The database holds the metadata; this holds the bytes. */
public interface MediaStorage {

  /** Stores the bytes under {@code fileName}. Fails when a file of that name exists. */
  Mono<Void> save(String fileName, byte[] content);

  /** The stored file, or empty when there is none. */
  Mono<Resource> open(String fileName);

  /**
   * Writes a stream to the upload file of {@code stem} (32 hex characters) as it arrives, without holding it in
   * memory (layout spec, Requirement 12.3). The upload file is never served. On an error or a cancel it is removed.
   */
  Mono<Void> writeUpload(String stem, Flux<DataBuffer> content);

  /** Moves the upload file of {@code stem} to {@code fileName} in one step. */
  Mono<Void> keepUpload(String stem, String fileName);

  /** Removes the upload file of {@code stem}. Succeeds when there is none. */
  Mono<Void> discardUpload(String stem);

  /** Removes the file. Succeeds when there is none. */
  Mono<Void> delete(String fileName);
}
