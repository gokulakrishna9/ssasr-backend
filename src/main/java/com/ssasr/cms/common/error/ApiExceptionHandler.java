package com.ssasr.cms.common.error;

import com.ssasr.cms.common.web.CorrelationIdFilter;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.reactive.result.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Turns every failure into an RFC 9457 {@code application/problem+json} body that carries the correlation ID
 * and, for 400, the failing fields. A 500 never shows a stack trace, class name or SQL text (Requirement 11.6).
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

  // ---- our own exceptions ----

  @ExceptionHandler(InvalidRequestException.class)
  Mono<ResponseEntity<Object>> invalid(InvalidRequestException ex, ServerWebExchange exchange) {
    ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "Invalid request", "One or more fields are invalid.", exchange);
    pd.setProperty("errors", ex.errors());
    return respond(pd, null);
  }

  @ExceptionHandler(NotFoundException.class)
  Mono<ResponseEntity<Object>> notFound(NotFoundException ex, ServerWebExchange exchange) {
    return respond(problem(HttpStatus.NOT_FOUND, "Not found", ex.getMessage(), exchange), null);
  }

  @ExceptionHandler(UnauthorizedException.class)
  Mono<ResponseEntity<Object>> unauthorizedCredentials(UnauthorizedException ex, ServerWebExchange exchange) {
    return respond(problem(HttpStatus.UNAUTHORIZED, "Unauthorized", ex.getMessage(), exchange), null);
  }

  @ExceptionHandler(ConflictException.class)
  Mono<ResponseEntity<Object>> conflict(ConflictException ex, ServerWebExchange exchange) {
    return respond(problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage(), exchange), null);
  }

  @ExceptionHandler(RateLimitedException.class)
  Mono<ResponseEntity<Object>> rateLimited(RateLimitedException ex, ServerWebExchange exchange) {
    HttpHeaders headers = new HttpHeaders();
    headers.set(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, Math.round(ex.retryAfter().toMillis() / 1000.0))));
    return respond(problem(HttpStatus.TOO_MANY_REQUESTS, "Too many requests", ex.getMessage(), exchange), headers);
  }

  /** A request body larger than a configured limit (for example a multipart part over the disk limit). */
  @ExceptionHandler(DataBufferLimitException.class)
  Mono<ResponseEntity<Object>> tooLarge(ServerWebExchange exchange) {
    return respond(problem(HttpStatus.CONTENT_TOO_LARGE, "Too large", "The request body is larger than allowed.", exchange), null);
  }

  // ---- data layer ----

  @ExceptionHandler(OptimisticLockingFailureException.class)
  Mono<ResponseEntity<Object>> staleVersion(ServerWebExchange exchange) {
    return respond(problem(HttpStatus.CONFLICT, "Conflict",
        "Someone else changed this record. Reload it and apply your change again.", exchange), null);
  }

  /** Duplicate keys and broken foreign keys. A failed CHECK constraint is not a DataIntegrityViolationException and ends in the 500 handler. */
  @ExceptionHandler(DataIntegrityViolationException.class)
  Mono<ResponseEntity<Object>> integrity(DataIntegrityViolationException ex, ServerWebExchange exchange) {
    LOG.warn("Data integrity violation: {}", ex.getClass().getSimpleName());
    return respond(problem(HttpStatus.CONFLICT, "Conflict", "The change conflicts with existing data.", exchange), null);
  }

  // ---- security ----

  @ExceptionHandler(AccessDeniedException.class)
  Mono<ResponseEntity<Object>> denied(ServerWebExchange exchange) {
    return respond(problem(HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to do this.", exchange), null);
  }

  @ExceptionHandler(AuthenticationException.class)
  Mono<ResponseEntity<Object>> unauthenticated(ServerWebExchange exchange) {
    return respond(problem(HttpStatus.UNAUTHORIZED, "Unauthorized", "Sign in to continue.", exchange), null);
  }

  // ---- everything else ----

  @ExceptionHandler(Exception.class)
  Mono<ResponseEntity<Object>> unexpected(Exception ex, ServerWebExchange exchange) {
    // The stack trace goes to the log (with the correlation ID in the MDC), never to the client.
    LOG.error("Unexpected error on {} {}", exchange.getRequest().getMethod(),
        exchange.getRequest().getPath().pathWithinApplication().value(), ex);
    return respond(problem(HttpStatus.INTERNAL_SERVER_ERROR, "Server error",
        "Something went wrong. Quote the correlation ID when you report it.", exchange), null);
  }

  // ---- framework exceptions: add the fields and the correlation ID ----

  @Override
  protected Mono<ResponseEntity<Object>> handleWebExchangeBindException(
      WebExchangeBindException ex, HttpHeaders headers, HttpStatusCode status, ServerWebExchange exchange) {
    List<FieldProblem> errors = new ArrayList<>();
    for (ObjectError error : ex.getAllErrors()) {
      String field = error instanceof FieldError fe ? fe.getField() : error.getObjectName();
      errors.add(new FieldProblem(field, error.getDefaultMessage()));
    }
    ex.getBody().setProperty("errors", errors);
    return super.handleWebExchangeBindException(ex, headers, status, exchange);
  }

  @Override
  protected Mono<ResponseEntity<Object>> handleHandlerMethodValidationException(
      HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, ServerWebExchange exchange) {
    List<FieldProblem> errors = new ArrayList<>();
    ex.getParameterValidationResults().forEach(result -> {
      String name = result.getMethodParameter().getParameterName();
      result.getResolvableErrors().forEach(e -> errors.add(new FieldProblem(name, e.getDefaultMessage())));
    });
    ex.getBody().setProperty("errors", errors);
    return super.handleHandlerMethodValidationException(ex, headers, status, exchange);
  }

  @Override
  protected Mono<ResponseEntity<Object>> handleExceptionInternal(
      Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, ServerWebExchange exchange) {
    // The parent builds the body from the exception when none is given. It is the same ProblemDetail instance, so the property set here ends up in the response.
    ProblemDetail pd = body instanceof ProblemDetail given ? given : (ex instanceof ErrorResponse er ? er.getBody() : null);
    if (pd != null) {
      pd.setProperty("correlationId", CorrelationIdFilter.idOf(exchange));
    }
    return super.handleExceptionInternal(ex, body, headers, status, exchange);
  }

  // ---- helpers ----

  private static ProblemDetail problem(HttpStatus status, String title, String detail, ServerWebExchange exchange) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
    pd.setTitle(title);
    pd.setProperty("correlationId", CorrelationIdFilter.idOf(exchange));
    return pd;
  }

  private static Mono<ResponseEntity<Object>> respond(ProblemDetail pd, HttpHeaders extra) {
    ResponseEntity.BodyBuilder builder = ResponseEntity.status(pd.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON);
    if (extra != null) {
      builder.headers(extra);
    }
    return Mono.just(builder.body(pd));
  }
}
