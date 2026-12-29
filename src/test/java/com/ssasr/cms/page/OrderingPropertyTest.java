package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.common.error.ConflictException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Feature: ssasr-backend, Property 7: A successful reorder yields a permutation of the same IDs with strictly
 * increasing {@code sort_order}, and a list that is not the current set is rejected. Validates: Requirements 6.1
 *
 * <p>Tabs and sections are reordered by the same rule ({@code TabService.reorder}, {@code SectionService.reorder}):
 * {@link Ordering#requireSameIds} first, then position {@code i} of the request gets {@link Ordering#position}. The
 * database side (one transaction, 409 to the client) is covered by the API tests.
 */
class OrderingPropertyTest {
  /** The current ids of a list and a reorder request for it. */
  record Case(List<Long> current, List<Long> requested) {}

  @Provide
  Arbitrary<Case> permutations() {
    return Arbitraries.randomValue(random -> {
      List<Long> current = ids(random);
      List<Long> requested = new ArrayList<>(current);
      Collections.shuffle(requested, random);
      return new Case(current, requested);
    });
  }

  /** A request that is not the current set: one id added, removed, repeated or replaced. */
  @Provide
  Arbitrary<Case> wrongSets() {
    return Arbitraries.randomValue(random -> {
      List<Long> current = ids(random);
      List<Long> requested = new ArrayList<>(current);
      Collections.shuffle(requested, random);
      long foreign = 1_000_000L + random.nextInt(1000);
      switch (current.isEmpty() ? 0 : random.nextInt(4)) {
        case 0 -> requested.add(random.nextInt(requested.size() + 1), foreign);
        case 1 -> requested.remove(random.nextInt(requested.size()));
        case 2 -> requested.add(requested.get(random.nextInt(requested.size())));
        default -> requested.set(random.nextInt(requested.size()), foreign);
      }
      return new Case(current, requested);
    });
  }

  @Property(tries = 1000)
  void aReorderIsAPermutationWithStrictlyIncreasingPositions(@ForAll("permutations") Case c) {
    Map<Long, Integer> sortOrder = reorder(c.current(), c.requested());

    List<Long> result = new ArrayList<>(sortOrder.keySet());
    result.sort(Comparator.comparing(sortOrder::get));
    assertThat(result).isEqualTo(c.requested());
    assertThat(new HashSet<>(result)).isEqualTo(new HashSet<>(c.current()));
    List<Integer> positions = result.stream().map(sortOrder::get).toList();
    for (int i = 1; i < positions.size(); i++) {
      assertThat(positions.get(i)).isGreaterThan(positions.get(i - 1));
    }
    // room for a later insert between neighbours and after the last one
    assertThat(positions).allSatisfy(p -> assertThat(p % Ordering.STEP).isZero());
  }

  @Property(tries = 1000)
  void aListThatIsNotTheCurrentSetIsRejected(@ForAll("wrongSets") Case c) {
    assertThatThrownBy(() -> Ordering.requireSameIds(c.requested(), c.current(), "sections"))
        .isInstanceOf(ConflictException.class);
  }

  /** What the services do with an accepted request: id at index i gets position(i). */
  private static Map<Long, Integer> reorder(List<Long> current, List<Long> requested) {
    Ordering.requireSameIds(requested, current, "tabs");
    Map<Long, Integer> sortOrder = new LinkedHashMap<>();
    for (int i = 0; i < requested.size(); i++) {
      sortOrder.put(requested.get(i), Ordering.position(i));
    }
    return sortOrder;
  }

  private static List<Long> ids(Random random) {
    int n = random.nextInt(25);
    List<Long> ids = new ArrayList<>();
    long next = 1 + random.nextInt(50);
    for (int i = 0; i < n; i++) {
      ids.add(next);
      next += 1 + random.nextInt(5);
    }
    Collections.shuffle(ids, random);
    return ids;
  }
}
