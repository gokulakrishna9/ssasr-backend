package com.ssasr.cms.media;

import com.ssasr.cms.common.config.SsasrProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Files in one directory ({@code ssasr.image-dir}): images, videos and documents. Only names the service generates are accepted: 32 hex
 * characters and a known extension. A name that does not match, or that resolves outside the directory,
 * is refused before the disk is touched, so no client-supplied text becomes part of a path.
 *
 * <p>A file is written to {@code <name>.part} and then moved into place, so a reader never sees half a file
 * and a crash leaves only a {@code .part} file that is never served.
 */
@Component
public class LocalDiskMediaStorage implements MediaStorage {
  private static final Logger LOG = LoggerFactory.getLogger(LocalDiskMediaStorage.class);
  static final Pattern FILE_NAME = Pattern.compile("[0-9a-f]{32}\\.(jpg|png|gif|webp|mp4|webm|pdf)");
  /** The temporary file of a streaming upload: a stem of 32 hex characters (layout spec, Requirement 12.3). */
  static final Pattern UPLOAD_NAME = Pattern.compile("[0-9a-f]{32}\\.upload");

  private final Path root;

  public LocalDiskMediaStorage(SsasrProperties properties) {
    this.root = Path.of(properties.imageDir()).toAbsolutePath().normalize();
    try {
      Files.createDirectories(root);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot create the image directory " + root, e);
    }
  }

  @Override
  public Mono<Void> save(String fileName, byte[] content) {
    return Mono.defer(() -> {
      Path target = resolve(fileName);
      Path part = resolve(fileName + ".part");
      return DataBufferUtils.write(Mono.just(DefaultDataBufferFactory.sharedInstance.wrap(content)), part,
              StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
          .then(Mono.fromCallable(() -> Files.move(part, target))
              .subscribeOn(Schedulers.boundedElastic()))
          .then()
          .onErrorResume(e -> deleteQuietly(part).then(Mono.error(e)));
    });
  }

  @Override
  public Mono<Resource> open(String fileName) {
    return Mono.defer(() -> {
      Path path = resolve(fileName);
      return Mono.fromCallable(() -> Files.isRegularFile(path))
          .subscribeOn(Schedulers.boundedElastic())
          .filter(exists -> exists)
          .map(exists -> (Resource) new FileSystemResource(path));
    });
  }

  @Override
  public Mono<Void> delete(String fileName) {
    return Mono.defer(() -> {
      Path path = resolve(fileName);
      return Mono.fromCallable(() -> Files.deleteIfExists(path)).subscribeOn(Schedulers.boundedElastic()).then();
    });
  }

  @Override
  public Mono<Void> writeUpload(String stem, Flux<DataBuffer> content) {
    return Mono.defer(() -> {
      Path upload = resolve(stem + ".upload");
      return DataBufferUtils.write(content, upload, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
          .onErrorResume(e -> deleteQuietly(upload).then(Mono.error(e)))
          // the client went away: nothing reads the file, so it goes
          .doOnCancel(() -> deleteQuietly(upload).subscribe());
    });
  }

  @Override
  public Mono<Void> keepUpload(String stem, String fileName) {
    return Mono.defer(() -> {
      Path upload = resolve(stem + ".upload");
      Path target = resolve(fileName);
      return Mono.fromCallable(() -> Files.move(upload, target, StandardCopyOption.ATOMIC_MOVE))
          .subscribeOn(Schedulers.boundedElastic())
          .then()
          .onErrorResume(e -> deleteQuietly(upload).then(Mono.error(e)));
    });
  }

  @Override
  public Mono<Void> discardUpload(String stem) {
    return Mono.defer(() -> deleteQuietly(resolve(stem + ".upload")));
  }

  private Mono<Void> deleteQuietly(Path path) {
    return Mono.fromCallable(() -> Files.deleteIfExists(path))
        .subscribeOn(Schedulers.boundedElastic())
        .onErrorResume(e -> {
          LOG.warn("Could not remove a partial upload file: {}", e.getClass().getSimpleName());
          return Mono.empty();
        })
        .then();
  }

  /**
   * The path of a stored name; the name must be one this class generates (optionally with {@code .part}), or the
   * upload file of a streaming upload.
   */
  private Path resolve(String name) {
    String bare = name.endsWith(".part") ? name.substring(0, name.length() - ".part".length()) : name;
    if (!FILE_NAME.matcher(bare).matches() && !UPLOAD_NAME.matcher(name).matches()) {
      throw new IllegalArgumentException("Not a stored file name");
    }
    Path path = root.resolve(name).normalize();
    if (!path.startsWith(root) || !root.equals(path.getParent())) {
      throw new IllegalArgumentException("Not inside the image directory");
    }
    return path;
  }
}
