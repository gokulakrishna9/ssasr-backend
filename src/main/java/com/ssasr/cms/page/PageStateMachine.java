package com.ssasr.cms.page;

import java.util.Locale;

/**
 * The page life cycle (Requirement 6.5). A pure class: no database, no clock.
 *
 * <pre>
 * DRAFT --publish--> PUBLISHED --unpublish--> DRAFT
 * PUBLISHED --archive--> ARCHIVED --restore--> DRAFT
 * </pre>
 */
public final class PageStateMachine {
  public enum Action {
    PUBLISH, UNPUBLISH, ARCHIVE, RESTORE
  }

  private PageStateMachine() {}

  /** The state after {@code action}, or {@link IllegalStateTransitionException} (HTTP 409) when it is not allowed. */
  public static PageState apply(PageState from, Action action) {
    PageState to = switch (action) {
      case PUBLISH -> from == PageState.DRAFT ? PageState.PUBLISHED : null;
      case UNPUBLISH -> from == PageState.PUBLISHED ? PageState.DRAFT : null;
      case ARCHIVE -> from == PageState.PUBLISHED ? PageState.ARCHIVED : null;
      case RESTORE -> from == PageState.ARCHIVED ? PageState.DRAFT : null;
    };
    if (to == null) {
      throw new IllegalStateTransitionException("This page is %s, so it cannot be %s."
          .formatted(from.name().toLowerCase(Locale.ROOT), pastTense(action)));
    }
    return to;
  }

  private static String pastTense(Action action) {
    return switch (action) {
      case PUBLISH -> "published";
      case UNPUBLISH -> "unpublished";
      case ARCHIVE -> "archived";
      case RESTORE -> "restored";
    };
  }
}
