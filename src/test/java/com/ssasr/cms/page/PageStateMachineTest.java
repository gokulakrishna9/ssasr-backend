package com.ssasr.cms.page;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.page.PageStateMachine.Action;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Requirement 6.5: the only allowed changes are DRAFT to PUBLISHED, PUBLISHED to DRAFT or ARCHIVED, ARCHIVED to DRAFT. */
class PageStateMachineTest {
  private static final Map<PageState, Map<Action, PageState>> ALLOWED = Map.of(
      PageState.DRAFT, Map.of(Action.PUBLISH, PageState.PUBLISHED),
      PageState.PUBLISHED, Map.of(Action.UNPUBLISH, PageState.DRAFT, Action.ARCHIVE, PageState.ARCHIVED),
      PageState.ARCHIVED, Map.of(Action.RESTORE, PageState.DRAFT));

  @Test
  void everyStateAndActionGivesTheAllowedResultOrAConflict() {
    for (PageState from : PageState.values()) {
      for (Action action : Action.values()) {
        PageState expected = ALLOWED.get(from).get(action);
        if (expected != null) {
          assertThat(PageStateMachine.apply(from, action)).as("%s %s", from, action).isEqualTo(expected);
        } else {
          assertThatThrownBy(() -> PageStateMachine.apply(from, action))
              .as("%s %s", from, action).isInstanceOf(IllegalStateTransitionException.class);
        }
      }
    }
  }

  @Test
  void theMessageNamesTheStateAndTheAction() {
    assertThatThrownBy(() -> PageStateMachine.apply(PageState.ARCHIVED, Action.PUBLISH))
        .hasMessage("This page is archived, so it cannot be published.");
  }
}