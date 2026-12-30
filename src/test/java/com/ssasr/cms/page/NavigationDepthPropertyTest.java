package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Feature: ssasr-single-image-and-layout, Property 2: For any sequence of page creates and moves, no Page ever has a
 * grandparent. Validates: Requirements 17.2, 18.7
 *
 * <p>An in-memory tree applies each operation only when {@link DepthRule} allows it, with the same facts PageService
 * looks up (the new parent's own parent, whether the page has children). The database side is in NavigationApiTest.
 */
class NavigationDepthPropertyTest {

  /** Create a page (index = new id) under {@code parent}, or move page {@code page} under {@code parent}. */
  record Op(boolean create, int page, Integer parent, PageKind kind) {}

  @Provide
  Arbitrary<List<Op>> scripts() {
    Arbitrary<Op> op = Combinators.combine(
        Arbitraries.of(true, true, false),
        Arbitraries.integers().between(0, 30),
        Arbitraries.integers().between(-1, 30),
        Arbitraries.of(PageKind.CONTENT, PageKind.CONTENT, PageKind.CONTENT, PageKind.GROUP))
        .as((create, page, parent, kind) -> new Op(create, page, parent < 0 ? null : parent, kind));
    return op.list().ofMinSize(1).ofMaxSize(60);
  }

  @Property(tries = 500)
  void noPageEverHasAGrandparent(@ForAll("scripts") List<Op> script) {
    Map<Integer, Integer> parentOf = new HashMap<>();   // page -> parent (null = top level)
    Map<Integer, PageKind> kindOf = new HashMap<>();
    List<Integer> ids = new ArrayList<>();
    for (Op op : script) {
      Integer parent = op.parent() == null || ids.isEmpty() ? null : ids.get(op.parent() % ids.size());
      if (op.create()) {
        int id = ids.size();
        if (allowed(op.kind(), parent, null, parentOf)) {
          ids.add(id);
          parentOf.put(id, parent);
          kindOf.put(id, op.kind());
        }
      } else if (!ids.isEmpty()) {
        int page = ids.get(op.page() % ids.size());
        if (parent != null && (parent == page || isBelow(parent, page, parentOf))) {
          continue; // the cycle check refuses it before the depth rule
        }
        if (allowed(kindOf.get(page), parent, page, parentOf)) {
          parentOf.put(page, parent);
        }
      }
      for (int id : ids) {
        Integer p = parentOf.get(id);
        assertThat(p == null || parentOf.get(p) == null).as("page %d has a grandparent after %s", id, op).isTrue();
      }
    }
  }

  private static boolean allowed(PageKind kind, Integer parent, Integer page, Map<Integer, Integer> parentOf) {
    if (parent == null) {
      return DepthRule.refusal(kind, null, true, false).isEmpty();
    }
    boolean hasChildren = page != null && parentOf.containsValue(page);
    return DepthRule.refusal(kind, "Parent " + parent, parentOf.get(parent) == null, hasChildren).isEmpty();
  }

  private static boolean isBelow(int candidate, int page, Map<Integer, Integer> parentOf) {
    for (Integer p = parentOf.get(candidate); p != null; p = parentOf.get(p)) {
      if (p == page) {
        return true;
      }
    }
    return false;
  }
}
