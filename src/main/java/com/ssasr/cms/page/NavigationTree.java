package com.ssasr.cms.page;

import com.ssasr.cms.common.time.Times;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The menu as a tree (Requirement 5.2), with no database and no clock. The input is every page that is PUBLISHED
 * and shown in the menu. A page whose parent is not in that set is not reachable from a root, so an unpublished (or
 * menu-hidden) parent hides its whole subtree. Siblings follow {@code sort_order}, then the id.
 */
public final class NavigationTree {
  private NavigationTree() {}

  public static List<NavNode> build(List<Page> shown) {
    Map<Long, List<Page>> childrenOf = new HashMap<>();
    List<Page> roots = new ArrayList<>();
    for (Page page : shown) {
      if (page.getParentId() == null) {
        roots.add(page);
      } else {
        childrenOf.computeIfAbsent(page.getParentId(), k -> new ArrayList<>()).add(page);
      }
    }
    return nodes(roots, childrenOf, 0);
  }

  private static List<NavNode> nodes(List<Page> pages, Map<Long, List<Page>> childrenOf, int depth) {
    if (depth > 50) {
      return List.of(); // the page tree is checked for loops on write; this only guards against bad data
    }
    return pages.stream()
        .sorted(Comparator.comparingInt(Page::getSortOrder).thenComparing(Page::getId))
        .map(p -> new NavNode(p.getPath(), p.getMenuLabel(), p.getKind(),
            p.getKind() == PageKind.LINK ? p.getLinkTarget() : null,
            nodes(childrenOf.getOrDefault(p.getId(), List.of()), childrenOf, depth + 1)))
        .toList();
  }

  /** {@code W/"nav-<count>-<latest updated_at in millis>"}: a page that is added, removed or changed moves one of the two. */
  public static String etag(List<Page> shown) {
    long latest = shown.stream().mapToLong(p -> Times.instant(p.getUpdatedAt()).toEpochMilli()).max().orElse(0);
    return "W/\"nav-" + shown.size() + "-" + latest + "\"";
  }
}