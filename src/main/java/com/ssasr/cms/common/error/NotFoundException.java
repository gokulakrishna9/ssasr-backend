package com.ssasr.cms.common.error;

/** The record does not exist or may not be seen. Answered with HTTP 404 and no hint which of the two. */
public class NotFoundException extends RuntimeException {

  public NotFoundException(String message) {
    super(message);
  }
}
