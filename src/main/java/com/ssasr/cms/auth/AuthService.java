package com.ssasr.cms.auth;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.common.error.RateLimitedException;
import com.ssasr.cms.common.error.UnauthorizedException;
import com.ssasr.cms.common.time.Times;
import com.ssasr.cms.common.web.EmailMasker;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/** Login, refresh, logout and password change (Requirements 4.1 to 4.4). */
@Service
public class AuthService {

  /** The same text for a wrong password, an unknown email and a deactivated account. */
  static final String BAD_CREDENTIALS = "Email or password is incorrect.";
  static final String LOCKED = "Too many failed sign-in attempts. Try again later.";
  static final String BAD_SESSION = "Your session has ended. Sign in again.";

  private record Failure(AppUser user, boolean locked) {}

  private final AppUserRepository users;
  private final PasswordService passwords;
  private final JwtService jwt;
  private final RefreshTokenService refreshTokens;
  private final UnknownEmailThrottle unknownEmails;
  private final AuditService audit;
  private final TransactionalOperator tx;
  private final Clock clock;
  private final int maxFailures;
  private final Duration lockFor;

  public AuthService(AppUserRepository users, PasswordService passwords, JwtService jwt, RefreshTokenService refreshTokens,
      UnknownEmailThrottle unknownEmails, AuditService audit, TransactionalOperator tx, Clock clock, SsasrProperties properties) {
    this.users = users;
    this.passwords = passwords;
    this.jwt = jwt;
    this.refreshTokens = refreshTokens;
    this.unknownEmails = unknownEmails;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
    this.maxFailures = properties.login().maxFailures();
    this.lockFor = Duration.ofMinutes(properties.login().lockMinutes());
  }

  // ---- login ----

  public Mono<AuthResult> login(String rawEmail, String password) {
    String email = rawEmail.trim();
    return users.findByEmail(email)
        .flatMap(user -> loginKnown(user, password))
        .switchIfEmpty(Mono.defer(() -> loginUnknown(email, password)));
  }

  private Mono<AuthResult> loginKnown(AppUser user, String password) {
    LocalDateTime now = Times.now(clock);
    if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
      return Mono.error(new RateLimitedException(LOCKED, Duration.between(now, user.getLockedUntil())));
    }
    return passwords.matches(password, user.getPasswordHash()).flatMap(correct ->
        correct && user.isActive() ? succeed(user) : fail(user, correct ? "inactive account" : "wrong password"));
  }

  private Mono<AuthResult> succeed(AppUser user) {
    Mono<?> reset = user.getFailedLogins() != 0 || user.getLockedUntil() != null
        ? users.resetFailures(user.getId()) : Mono.empty();
    return reset.then(issue(user))
        .flatMap(result -> audit.record(user.getId(), AuditActions.LOGIN, AuditActions.USER, user.getId(), null).thenReturn(result));
  }

  /** Counts the failure under a row lock, so two parallel attempts cannot both read the same count. */
  private Mono<AuthResult> fail(AppUser user, String reason) {
    return tx.transactional(users.findByIdForUpdate(user.getId()).flatMap(row -> {
          LocalDateTime now = Times.now(clock);
          if (row.getLockedUntil() != null && row.getLockedUntil().isAfter(now)) {
            return Mono.just(new Failure(row, true)); // a parallel attempt locked it a moment ago
          }
          boolean lockFinished = row.getLockedUntil() != null; // a finished lock starts a new count
          int count = (lockFinished ? 0 : row.getFailedLogins()) + 1;
          row.setFailedLogins(count);
          row.setLockedUntil(count >= maxFailures ? now.plus(lockFor) : null);
          return users.save(row).map(saved -> new Failure(saved, saved.getLockedUntil() != null));
        }))
        .flatMap(failure -> {
          String who = EmailMasker.mask(user.getEmail());
          if (failure.locked()) {
            LocalDateTime now = Times.now(clock);
            Duration wait = Duration.between(now, failure.user().getLockedUntil());
            return audit.record(user.getId(), AuditActions.LOGIN_FAILED, AuditActions.USER, user.getId(),
                    "%s (%s); locked for %d minutes".formatted(who, reason, lockFor.toMinutes()))
                .then(Mono.<AuthResult>error(new RateLimitedException(LOCKED, wait)));
          }
          return audit.record(user.getId(), AuditActions.LOGIN_FAILED, AuditActions.USER, user.getId(), "%s (%s)".formatted(who, reason))
              .then(Mono.<AuthResult>error(new UnauthorizedException(BAD_CREDENTIALS)));
        });
  }

  /** No such account. Same answer, same time (a dummy hash is checked), and the same lock after the same number of failures. */
  private Mono<AuthResult> loginUnknown(String email, String password) {
    LocalDateTime now = Times.now(clock);
    Duration stillLocked = unknownEmails.lockedFor(email, now);
    if (!stillLocked.isZero()) {
      return Mono.error(new RateLimitedException(LOCKED, stillLocked));
    }
    return passwords.matchesNothing(password).then(Mono.defer(() -> {
      Duration lock = unknownEmails.recordFailure(email, Times.now(clock), maxFailures, lockFor);
      Mono<AuthResult> outcome = lock.isZero()
          ? Mono.error(new UnauthorizedException(BAD_CREDENTIALS))
          : Mono.error(new RateLimitedException(LOCKED, lock));
      return audit.record(null, AuditActions.LOGIN_FAILED, AuditActions.USER, null, EmailMasker.mask(email) + " (unknown email)")
          .then(outcome);
    }));
  }

  // ---- refresh and logout ----

  public Mono<AuthResult> refresh(String rawRefreshToken) {
    return refreshTokens.rotate(rawRefreshToken).flatMap(rotation -> switch (rotation) {
      case RefreshTokenService.Rotation.Accepted accepted -> users.findById(accepted.userId())
          .filter(AppUser::isActive)
          .flatMap(this::issue)
          .switchIfEmpty(Mono.error(new UnauthorizedException(BAD_SESSION)));
      case RefreshTokenService.Rotation.Rejected rejected -> {
        Mono<Void> note = rejected.reused()
            ? audit.record(rejected.userId(), AuditActions.TOKEN_REUSE, AuditActions.USER, rejected.userId(),
                "A used refresh token was presented again; every session of the user was revoked")
            : Mono.empty();
        yield note.then(Mono.<AuthResult>error(new UnauthorizedException(BAD_SESSION)));
      }
    });
  }

  public Mono<Void> logout(String rawRefreshToken) {
    return refreshTokens.revoke(rawRefreshToken);
  }

  // ---- password change ----

  public Mono<AuthResult> changePassword(long userId, String currentPassword, String newPassword) {
    return users.findById(userId)
        .filter(AppUser::isActive)
        .switchIfEmpty(Mono.error(new UnauthorizedException(BAD_SESSION)))
        .flatMap(user -> {
          passwords.validate("newPassword", newPassword);
          if (newPassword.equals(currentPassword)) {
            throw InvalidRequestException.of("newPassword", "must be different from the current password");
          }
          return passwords.matches(currentPassword, user.getPasswordHash()).flatMap(correct -> {
            if (!correct) {
              return Mono.error(InvalidRequestException.of("currentPassword", "is incorrect"));
            }
            return passwords.encode(newPassword)
                .flatMap(hash -> tx.transactional(Mono.defer(() -> {
                  user.setPasswordHash(hash);
                  user.setMustChangePassword(false);
                  user.setFailedLogins(0);
                  user.setLockedUntil(null);
                  return users.save(user).flatMap(saved -> refreshTokens.revokeAll(saved.getId()).thenReturn(saved));
                })))
                .flatMap(saved -> audit.record(saved.getId(), AuditActions.PASSWORD_CHANGE, AuditActions.USER, saved.getId(), null)
                    .then(issue(saved)));
          });
        });
  }

  // ---- tokens ----

  private Mono<AuthResult> issue(AppUser user) {
    return refreshTokens.issue(user.getId()).map(refresh -> new AuthResult(
        new LoginResponse(jwt.createAccessToken(user), "Bearer", jwt.accessTtl().toSeconds(), user.isMustChangePassword(), UserSummary.of(user)),
        refresh.rawToken(),
        refresh.maxAge()));
  }
}
