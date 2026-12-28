package com.ssasr.cms.auth;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Failed-login counting for emails that have no account. Known accounts keep their count in the database; an
 * unknown email has no row, so its count lives here (in memory, bounded, per instance). Without it, the 429 after
 * five failures would tell an attacker which emails exist.
 */
@Component
public class UnknownEmailThrottle {

  static final int MAX_ENTRIES = 10_000;

  private record State(int failures, LocalDateTime lockedUntil) {}

  private final Map<String, State> states = new ConcurrentHashMap<>();

  /** How long this email is still locked; {@link Duration#ZERO} when it is not. */
  public Duration lockedFor(String email, LocalDateTime now) {
    State state = states.get(key(email));
    if (state == null || state.lockedUntil() == null || !state.lockedUntil().isAfter(now)) {
      return Duration.ZERO;
    }
    return Duration.between(now, state.lockedUntil());
  }

  /** Counts a failure. Returns the lock time when the email is now locked, otherwise {@link Duration#ZERO}. */
  public Duration recordFailure(String email, LocalDateTime now, int maxFailures, Duration lockFor) {
    if (states.size() >= MAX_ENTRIES) {
      evict(now);
    }
    State next = states.compute(key(email), (k, old) -> {
      if (old != null && old.lockedUntil() != null && old.lockedUntil().isAfter(now)) {
        return old; // already locked: a late failure does not extend the lock
      }
      boolean fresh = old == null || old.lockedUntil() != null; // a finished lock starts a new count
      int count = (fresh ? 0 : old.failures()) + 1;
      return new State(count, count >= maxFailures ? now.plus(lockFor) : null);
    });
    return next.lockedUntil() == null ? Duration.ZERO : Duration.between(now, next.lockedUntil());
  }

  /** Drops finished locks, and everything if that is not enough: a flood of random emails must not fill memory. */
  private void evict(LocalDateTime now) {
    for (Iterator<Map.Entry<String, State>> it = states.entrySet().iterator(); it.hasNext(); ) {
      State s = it.next().getValue();
      if (s.lockedUntil() != null && !s.lockedUntil().isAfter(now)) {
        it.remove();
      }
    }
    if (states.size() >= MAX_ENTRIES) {
      states.clear();
    }
  }

  int size() {
    return states.size();
  }

  private static String key(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }
}
