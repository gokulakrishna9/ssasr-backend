package com.ssasr.cms.common.error;

/** Credentials or a session are not valid (HTTP 401). The message is shown to the user, so it must not reveal which part was wrong. */
public class UnauthorizedException extends RuntimeException {

  public UnauthorizedException(String message) {
    super(message);
  }
}
