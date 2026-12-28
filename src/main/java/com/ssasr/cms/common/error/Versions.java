package com.ssasr.cms.common.error;

import java.util.Objects;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * The optimistic-locking check for updates (Requirement 6.6). An update carries the {@code version} the client
 * read. When the stored record has moved on, the update fails with HTTP 409 and nothing is overwritten. The
 * {@code @Version} column makes the save itself fail too, so two requests that pass this check at the same
 * moment cannot both win.
 */
public final class Versions {
  private Versions() {}

  public static void require(Long current, Long supplied) {
    if (!Objects.equals(current, supplied)) {
      throw new OptimisticLockingFailureException("stale version");
    }
  }
}
