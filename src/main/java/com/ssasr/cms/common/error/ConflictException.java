package com.ssasr.cms.common.error;

/** The change conflicts with the current state (HTTP 409): a stale version, a duplicate path, a forbidden state change. */
public class ConflictException extends RuntimeException {

  public ConflictException(String message) {
    super(message);
  }
}
