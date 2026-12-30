package com.ssasr.cms.site;

import com.ssasr.cms.common.config.SsasrProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * The website build on disk (Requirements 2, 5). Checked once at start-up: without a directory (SSASR_WEB_DIR),
 * without {@code index.html}, or with an {@code index.html} that has no nonce placeholder, the backend serves the
 * API only and logs one warning. File look-ups run on {@code boundedElastic}, never on an event-loop thread.
 */
@Component
public class WebsiteFiles {

  private static final Logger LOG = LoggerFactory.getLogger(WebsiteFiles.class);

  /** A regular file inside the website directory, with what the cache headers need. */
  public record Found(Path path, long size, Instant lastModified) {}

  private final Path root;      // real path of the directory, or null when the website is not served
  private final IndexHtml index;
  private final Path indexPath;

  public WebsiteFiles(SsasrProperties properties) {
    String dir = properties.web() == null ? null : properties.web().dir();
    Path realRoot = null;
    IndexHtml page = null;
    if (dir == null || dir.isBlank()) {
      LOG.warn("No website directory (SSASR_WEB_DIR); serving the API only");
    } else {
      try {
        realRoot = Path.of(dir).toRealPath();
        Path indexFile = realRoot.resolve("index.html");
        if (!Files.isRegularFile(indexFile)) {
          LOG.warn("The website directory has no index.html; serving the API only");
        } else {
          page = IndexHtml.of(Files.readString(indexFile, StandardCharsets.UTF_8));
          if (page == null) {
            LOG.warn("index.html has no nonce placeholder (html.cspNonce in vite.config.ts); serving the API only");
          }
        }
      } catch (IOException | RuntimeException e) {
        LOG.warn("The website directory cannot be read ({}); serving the API only", e.getClass().getSimpleName());
      }
    }
    this.index = page;
    this.root = page == null ? null : realRoot;
    Path realIndex = null;
    if (page != null) {
      try {
        realIndex = realRoot.resolve("index.html").toRealPath();
      } catch (IOException e) {
        realIndex = realRoot.resolve("index.html");
      }
    }
    this.indexPath = realIndex;
    if (page != null) {
      LOG.info("Serving the website from {}", root);
    }
  }

  public boolean available() {
    return index != null;
  }

  public IndexHtml index() {
    return index;
  }

  /** The regular file a checked relative name points to, if it exists inside the directory. */
  public Mono<Optional<Found>> find(String relative) {
    if (!available()) {
      return Mono.just(Optional.empty());
    }
    return Mono.fromCallable(() -> lookUp(relative)).subscribeOn(Schedulers.boundedElastic());
  }

  /** True when the file is {@code index.html} itself, however the request spelled it (Windows ignores case). */
  public boolean isIndex(Found found) {
    return found.path().equals(indexPath);
  }

  private Optional<Found> lookUp(String relative) throws IOException {
    Path candidate = root.resolve(relative).normalize();
    if (!candidate.startsWith(root)) {
      return Optional.empty();
    }
    Path real;
    try {
      real = candidate.toRealPath();
    } catch (IOException e) {
      return Optional.empty();
    }
    // A link (or junction) that leads out of the directory is treated as missing.
    if (!real.startsWith(root)) {
      return Optional.empty();
    }
    BasicFileAttributes attributes = Files.readAttributes(real, BasicFileAttributes.class);
    if (!attributes.isRegularFile()) {
      return Optional.empty();
    }
    return Optional.of(new Found(real, attributes.size(), attributes.lastModifiedTime().toInstant()));
  }
}
