package com.ssasr.cms.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class UnknownEmailThrottleTest {

  private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 27, 10, 0);
  private static final Duration LOCK = Duration.ofMinutes(15);

  private final UnknownEmailThrottle throttle = new UnknownEmailThrottle();

  @Test
  void locksOnTheFifthFailureAndReportsHowLong() {
    for (int i = 1; i <= 4; i++) {
      assertThat(throttle.recordFailure("ghost@example.org", T0, 5, LOCK)).isEqualTo(Duration.ZERO);
      assertThat(throttle.lockedFor("ghost@example.org", T0)).isEqualTo(Duration.ZERO);
    }
    assertThat(throttle.recordFailure("ghost@example.org", T0, 5, LOCK)).isEqualTo(LOCK);
    assertThat(throttle.lockedFor("ghost@example.org", T0.plusMinutes(5))).isEqualTo(Duration.ofMinutes(10));
  }

  @Test
  void theLockEndsAndTheCountStartsAgain() {
    for (int i = 0; i < 5; i++) {
      throttle.recordFailure("ghost@example.org", T0, 5, LOCK);
    }
    LocalDateTime later = T0.plusMinutes(15);
    assertThat(throttle.lockedFor("ghost@example.org", later)).isEqualTo(Duration.ZERO);
    assertThat(throttle.recordFailure("ghost@example.org", later, 5, LOCK)).as("first failure of a new count").isEqualTo(Duration.ZERO);
  }

  @Test
  void aLateFailureDoesNotExtendAnExistingLock() {
    for (int i = 0; i < 5; i++) {
      throttle.recordFailure("ghost@example.org", T0, 5, LOCK);
    }
    Duration remaining = throttle.recordFailure("ghost@example.org", T0.plusMinutes(10), 5, LOCK);
    assertThat(remaining).isEqualTo(Duration.ofMinutes(5));
  }

  @Test
  void emailsAreComparedIgnoringCaseAndSpaces() {
    for (int i = 0; i < 5; i++) {
      throttle.recordFailure(i % 2 == 0 ? "Ghost@Example.org" : " ghost@example.org ", T0, 5, LOCK);
    }
    assertThat(throttle.lockedFor("GHOST@EXAMPLE.ORG", T0)).isEqualTo(LOCK);
    assertThat(throttle.lockedFor("other@example.org", T0)).isEqualTo(Duration.ZERO);
  }

  @Test
  void aFloodOfRandomEmailsCannotFillMemory() {
    for (int i = 0; i < UnknownEmailThrottle.MAX_ENTRIES * 3; i++) {
      throttle.recordFailure("random-" + i + "@example.org", T0, 5, LOCK);
    }
    assertThat(throttle.size()).isLessThanOrEqualTo(UnknownEmailThrottle.MAX_ENTRIES);
  }
}
