package com.ssasr.cms.auth;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.error.ConflictException;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.common.error.NotFoundException;
import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.common.paging.PageResponse;
import com.ssasr.cms.common.time.Times;
import com.ssasr.cms.common.web.EmailMasker;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/** User management for ADMINs (Requirement 4.7). */
@Service
public class UserService {

  private final AppUserRepository users;
  private final PasswordService passwords;
  private final RefreshTokenService refreshTokens;
  private final AuditService audit;
  private final TransactionalOperator tx;
  private final Clock clock;

  public UserService(AppUserRepository users, PasswordService passwords, RefreshTokenService refreshTokens,
      AuditService audit, TransactionalOperator tx, Clock clock) {
    this.users = users;
    this.passwords = passwords;
    this.refreshTokens = refreshTokens;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
  }

  public Mono<PageResponse<UserResponse>> list(PageParams params) {
    Mono<List<UserResponse>> items = users.findAllBy(PageRequest.of(params.page(), params.size(), Sort.by("id")))
        .map(UserResponse::of).collectList();
    return Mono.zip(items, users.count()).map(t -> PageResponse.of(t.getT1(), params, t.getT2()));
  }

  /** Creates the account with a generated password that must be changed at the first login. */
  public Mono<UserChangeResponse> create(CreateUserRequest request, long actorId) {
    String email = request.email().trim();
    return users.existsByEmail(email).flatMap(exists -> {
      if (exists) {
        return Mono.<UserChangeResponse>error(new ConflictException("A user with this email already exists."));
      }
      String temporary = passwords.generateTemporary();
      return passwords.encode(temporary).flatMap(hash -> {
        AppUser user = new AppUser();
        user.setEmail(email);
        user.setDisplayName(request.displayName().trim());
        user.setRole(request.role());
        user.setPasswordHash(hash);
        user.setActive(true);
        user.setMustChangePassword(true);
        user.setCreatedAt(Times.now(clock));
        return users.save(user);
      }).flatMap(saved -> audit.record(actorId, AuditActions.USER_CREATE, AuditActions.USER, saved.getId(),
              "%s as %s".formatted(EmailMasker.mask(saved.getEmail()), saved.getRole()))
          .thenReturn(new UserChangeResponse(UserResponse.of(saved), temporary)));
    });
  }

  /** Changes name, role, active flag, or resets the password. At least one ADMIN must stay active. */
  public Mono<UserChangeResponse> update(long id, UpdateUserRequest request, long actorId) {
    if (request.isEmpty()) {
      return Mono.error(InvalidRequestException.of("body", "must contain at least one field to change"));
    }
    return users.findById(id)
        .switchIfEmpty(Mono.error(new NotFoundException("User not found.")))
        .flatMap(user -> guardLastAdmin(user, request).thenReturn(user))
        .flatMap(user -> apply(user, request, actorId));
  }

  private Mono<Void> guardLastAdmin(AppUser user, UpdateUserRequest request) {
    boolean loosesAdmin = user.getRole() == Role.ADMIN && user.isActive()
        && ((request.role() != null && request.role() != Role.ADMIN) || Boolean.FALSE.equals(request.active()));
    if (!loosesAdmin) {
      return Mono.empty();
    }
    return users.countByRoleAndActive(Role.ADMIN, true).flatMap(admins ->
        admins <= 1 ? Mono.error(new ConflictException("At least one active ADMIN must remain.")) : Mono.<Void>empty());
  }

  private Mono<UserChangeResponse> apply(AppUser user, UpdateUserRequest request, long actorId) {
    List<String> changes = new ArrayList<>();
    boolean endSessions = false;
    boolean reset = Boolean.TRUE.equals(request.resetPassword());

    if (request.displayName() != null && !request.displayName().trim().equals(user.getDisplayName())) {
      user.setDisplayName(request.displayName().trim());
      changes.add("name");
    }
    if (request.role() != null && request.role() != user.getRole()) {
      changes.add("role %s -> %s".formatted(user.getRole(), request.role()));
      user.setRole(request.role()); // takes effect at the next refresh; a live access token keeps its role for up to 15 minutes
    }
    boolean deactivated = false;
    boolean activated = false;
    if (request.active() != null && request.active() != user.isActive()) {
      deactivated = !request.active();
      activated = request.active();
      user.setActive(request.active());
      endSessions |= deactivated;
    }
    String temporary = reset ? passwords.generateTemporary() : null;
    Mono<Void> hashStep = Mono.empty();
    if (reset) {
      endSessions = true;
      hashStep = passwords.encode(temporary).doOnNext(user::setPasswordHash).then();
      user.setMustChangePassword(true);
      user.setFailedLogins(0);
      user.setLockedUntil(null);
    }

    boolean revoke = endSessions;
    boolean wasDeactivated = deactivated;
    boolean wasActivated = activated;
    return hashStep.then(tx.transactional(Mono.defer(() -> users.save(user)
        .flatMap(saved -> (revoke ? refreshTokens.revokeAll(saved.getId()) : Mono.<Void>empty()).thenReturn(saved)))))
        .flatMap(saved -> {
          Mono<Void> trail = Mono.empty();
          if (wasDeactivated) {
            trail = trail.then(audit.record(actorId, AuditActions.USER_DEACTIVATE, AuditActions.USER, saved.getId(), EmailMasker.mask(saved.getEmail())));
          }
          if (wasActivated) {
            trail = trail.then(audit.record(actorId, AuditActions.USER_ACTIVATE, AuditActions.USER, saved.getId(), EmailMasker.mask(saved.getEmail())));
          }
          if (!changes.isEmpty()) {
            trail = trail.then(audit.record(actorId, AuditActions.USER_UPDATE, AuditActions.USER, saved.getId(), String.join("; ", changes)));
          }
          if (reset) {
            trail = trail.then(audit.record(actorId, AuditActions.PASSWORD_RESET, AuditActions.USER, saved.getId(), EmailMasker.mask(saved.getEmail())));
          }
          return trail.thenReturn(new UserChangeResponse(UserResponse.of(saved), temporary));
        });
  }
}
