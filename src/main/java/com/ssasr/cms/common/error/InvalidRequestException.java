package com.ssasr.cms.common.error;

import java.util.List;

/** The request is well formed but breaks a rule. Answered with HTTP 400 and the failing fields. */
public class InvalidRequestException extends RuntimeException {

  private final List<FieldProblem> errors;

  public InvalidRequestException(List<FieldProblem> errors) {
    super("Request is invalid");
    this.errors = List.copyOf(errors);
  }

  public static InvalidRequestException of(String field, String message) {
    return new InvalidRequestException(List.of(new FieldProblem(field, message)));
  }

  public List<FieldProblem> errors() {
    return errors;
  }
}
