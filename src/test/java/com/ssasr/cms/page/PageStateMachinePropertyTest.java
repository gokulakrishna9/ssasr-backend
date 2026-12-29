package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.page.PageStateMachine.Action;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;

/**
 * Feature: ssasr-backend, Property 6: Over any sequence of requested transitions, a Page ends in a state reachable only
 * through the allowed transitions, and rejected requests leave it unchanged. Validates: Requirements 6.5
 */
class PageStateMachinePropertyTest {
  /** The allowed transitions, written out independently of the implementation (design, "Page states"). */
  private static final Map<PageState, Map<Action, PageState>> ALLOWED = Map.of(
      PageState.DRAFT, Map.of(Action.PUBLISH, PageState.PUBLISHED),
      PageState.PUBLISHED, Map.of(Action.UNPUBLISH, PageState.DRAFT, Action.ARCHIVE, PageState.ARCHIVED),
      PageState.ARCHIVED, Map.of(Action.RESTORE, PageState.DRAFT));

  @Property(tries = 1000)
  void anySequenceFollowsOnlyTheAllowedTransitions(@ForAll @Size(max = 40) List<Action> requests) {
    PageState state = PageState.DRAFT; // every page is created as a draft
    Set<PageState> visited = EnumSet.of(state);
    for (Action action : requests) {
      PageState expected = ALLOWED.get(state).get(action);
      if (expected == null) {
        PageState before = state;
        assertThatThrownBy(() -> PageStateMachine.apply(before, action))
            .isInstanceOf(IllegalStateTransitionException.class);
        // the request was rejected, so the page keeps its state
      } else {
        state = PageStateMachine.apply(state, action);
        assertThat(state).isEqualTo(expected);
      }
      visited.add(state);
    }
    assertThat(visited).allSatisfy(s -> assertThat(reachableFromDraft()).contains(s));
  }

  /** ARCHIVED is reachable only through PUBLISHED: there is no direct way from DRAFT to ARCHIVED. */
  @Property(tries = 200)
  void aDraftIsNeverArchivedDirectly(@ForAll Action action) {
    if (action == Action.PUBLISH) {
      assertThat(PageStateMachine.apply(PageState.DRAFT, action)).isEqualTo(PageState.PUBLISHED);
    } else {
      assertThatThrownBy(() -> PageStateMachine.apply(PageState.DRAFT, action))
          .isInstanceOf(IllegalStateTransitionException.class);
    }
  }

  private static Set<PageState> reachableFromDraft() {
    Set<PageState> reached = EnumSet.of(PageState.DRAFT);
    boolean grew = true;
    while (grew) {
      grew = false;
      for (PageState from : EnumSet.copyOf(reached)) {
        grew |= reached.addAll(ALLOWED.get(from).values());
      }
    }
    return reached;
  }
}
