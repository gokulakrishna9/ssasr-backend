package com.ssasr.cms.page;

import com.ssasr.cms.common.error.ConflictException;
import java.util.HashSet;
import java.util.List;

/** The rule for reordering (design "Reordering"): the client sends every id of the list, and nothing else. */
final class Ordering {
  /** Positions are renumbered 10, 20, 30, ... so a later insert has room. */
  static final int STEP = 10;

  private Ordering() {}

  /** Fails with HTTP 409 when {@code requested} is not exactly the current ids (one was added, removed or repeated). */
  static void requireSameIds(List<Long> requested, List<Long> current, String what) {
    if (requested.size() != current.size() || !new HashSet<>(requested).equals(new HashSet<>(current))) {
      throw new ConflictException("The list of " + what + " has changed. Reload and try again.");
    }
  }

  static int position(int index) {
    return (index + 1) * STEP;
  }
}
