package com.ssasr.cms.common.time;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/** The database holds UTC {@link LocalDateTime} values; the API shows them as ISO-8601 instants ending in Z. */
public final class Times {

  private Times() {}

  /** The current UTC time, cut to milliseconds: that is what DATETIME(3) keeps, so a value read back equals the one written. */
  public static LocalDateTime now(Clock clock) {
    return LocalDateTime.now(clock.withZone(ZoneOffset.UTC)).truncatedTo(ChronoUnit.MILLIS);
  }

  public static Instant instant(LocalDateTime utc) {
    return utc == null ? null : utc.toInstant(ZoneOffset.UTC);
  }
}
