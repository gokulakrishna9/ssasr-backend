package com.ssasr.cms.common;

import com.ssasr.cms.common.error.ConflictException;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.common.error.NotFoundException;
import com.ssasr.cms.common.error.RateLimitedException;
import com.ssasr.cms.common.paging.PageParams;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Endpoints that each fail in one way, so the web basics can be tested without a database. */
@RestController
@RequestMapping("/api/v1")
public class TestApi {

  public static final Logger LOG = LoggerFactory.getLogger(TestApi.class);

  public record Body(@NotBlank String name, @Size(max = 5) String title) {}

  @GetMapping("/test/ok")
  Mono<Map<String, String>> ok() {
    return Mono.just(Map.of("status", "ok"));
  }

  /** Logs after a thread switch, to prove the correlation ID follows the request. */
  @GetMapping("/test/log")
  Mono<String> log() {
    return Mono.just("x").delayElement(Duration.ofMillis(20)).doOnNext(v -> LOG.info("inside the handler after a delay"));
  }

  @GetMapping("/test/boom")
  Mono<String> boom() {
    return Mono.error(new IllegalStateException("SELECT * FROM app_user WHERE password_hash = 'secret'"));
  }

  @GetMapping("/test/not-found")
  Mono<String> notFound() {
    return Mono.error(new NotFoundException("Page not found"));
  }

  @GetMapping("/test/conflict")
  Mono<String> conflict() {
    return Mono.error(new ConflictException("Path is already used"));
  }

  @GetMapping("/test/stale")
  Mono<String> stale() {
    return Mono.error(new OptimisticLockingFailureException("version 3 != 4"));
  }

  @GetMapping("/test/duplicate")
  Mono<String> duplicate() {
    return Mono.error(new DuplicateKeyException("Duplicate entry '/about' for key 'uk_page_path'"));
  }

  @GetMapping("/test/check")
  Mono<String> check() {
    return Mono.error(new DataAccessResourceFailureException("Check constraint 'ck_section_body' is violated"));
  }

  @GetMapping("/test/limited")
  Mono<String> limited() {
    return Mono.error(new RateLimitedException("Too many attempts", Duration.ofSeconds(90)));
  }

  @GetMapping("/test/denied")
  Mono<String> denied() {
    return Mono.error(new AccessDeniedException("method says no"));
  }

  @GetMapping("/test/unauthenticated")
  Mono<String> unauthenticated() {
    return Mono.error(new BadCredentialsException("bad"));
  }

  @GetMapping("/test/invalid")
  Mono<String> invalid() {
    return Mono.error(InvalidRequestException.of("path", "must not be empty"));
  }

  @PostMapping("/test/body")
  Mono<Map<String, String>> body(@Valid @RequestBody Body body) {
    return Mono.just(Map.of("name", body.name()));
  }

  @GetMapping("/test/page")
  Mono<PageParams> page(@RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
    return Mono.fromCallable(() -> PageParams.of(page, size));
  }

  @GetMapping("/admin/test")
  Mono<String> admin() {
    return Mono.just("admin");
  }

  @GetMapping("/admin/users/probe")
  Mono<String> usersProbe() {
    return Mono.just("users");
  }

  @GetMapping("/auth/test")
  Mono<String> auth() {
    return Mono.just("auth");
  }
}
