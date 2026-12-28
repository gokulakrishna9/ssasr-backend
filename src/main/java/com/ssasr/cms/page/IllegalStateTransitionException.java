package com.ssasr.cms.page;

import com.ssasr.cms.common.error.ConflictException;

/** The requested page state change is not allowed from the current state. Answered with HTTP 409. */
public class IllegalStateTransitionException extends ConflictException {
  public IllegalStateTransitionException(String message) {
    super(message);
  }
}
