package com.ssasr.cms.common.error;

import java.time.Duration;

/** Too many attempts (HTTP 429). The response carries a {@code Retry-After} header. */
public class RateLimitedException extends RuntimeException {

  private final Duration retryAfter;

  public RateLimitedException(String message, Duration retryAfter) {
    super(message);
    this.retryAfter = retryAfter;
  }

  public Duration retryAfter() {
    return retryAfter;
  }
}
