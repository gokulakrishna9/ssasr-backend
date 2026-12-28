package com.ssasr.cms.common.error;

/** One failing field in a 400 response. {@code field} is a property name or a JSON path. */
public record FieldProblem(String field, String message) {}
