package com.ssasr.cms.page;

import com.ssasr.cms.common.time.Times;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * The public menu. One query reads every published page that is in the menu; the tree and its ETag are built from
 * those rows and kept for 60 seconds. Any page write on this instance clears the cache at once ({@link #invalidate});
 * another instance would show a change within the 60 seconds.
 */
@Service
public class NavigationService {
  static final Duration TTL = Duration.ofSeconds(60);

  /** The tree and the tag it was built with, so that a 304 answer needs no query. */
  public record Snapshot(String etag, List<NavNode> nodes) {}

  private record Cached(Instant loadedAt, Snapshot snapshot) {}

  private final PageRepository pages;
  private final Clock clock;
  private final AtomicReference<Cached> cache = new AtomicReference<>();
  private final AtomicLong generation = new AtomicLong();

  public NavigationService(PageRepository pages, Clock clock) {
    this.pages = pages;
    this.clock = clock;
  }

  public Mono<Snapshot> current() {
    return Mono.defer(() -> {
      Cached cached = cache.get();
      Instant now = clock.instant();
      if (cached != null && now.isBefore(cached.loadedAt().plus(TTL))) {
        return Mono.just(cached.snapshot());
      }
      long startedAt = generation.get();
      return pages.findByStateAndShowInMenu(PageState.PUBLISHED, true).collectList()
          .map(rows -> new Snapshot(NavigationTree.etag(rows), NavigationTree.build(rows)))
          .doOnNext(snapshot -> {
            if (generation.get() == startedAt) { // a write during the read means this result may be old: do not keep it
              cache.set(new Cached(now, snapshot));
            }
          });
    });
  }

  /** Called after every page write. */
  public void invalidate() {
    generation.incrementAndGet();
    cache.set(null);
  }
}