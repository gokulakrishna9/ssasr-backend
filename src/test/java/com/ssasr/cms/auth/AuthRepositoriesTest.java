package com.ssasr.cms.auth;

import static com.ssasr.cms.testsupport.Fixtures.T0;
import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.audit.AuditLogRepository;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.MySqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AuthRepositoriesTest extends MySqlIntegrationTest {

  @Autowired AppUserRepository users;
  @Autowired RefreshTokenRepository tokens;
  @Autowired AuditLogRepository audit;

  private RefreshToken token(long userId, String hash, java.time.LocalDateTime expires) {
    RefreshToken t = new RefreshToken();
    t.setUserId(userId);
    t.setTokenHash(hash);
    t.setExpiresAt(expires);
    t.setCreatedAt(T0);
    return t;
  }

  @Test
  void usersAreFoundByEmailIgnoringCaseAndRoundTrip() {
    AppUser u = Fixtures.user("Editor@Example.org");
    u.setRole(Role.ADMIN);
    u.setMustChangePassword(true);
    u.setFailedLogins(2);
    u.setLockedUntil(T0.plusMinutes(15));
    users.save(u).block();

    AppUser found = users.findByEmail("editor@example.org").block();
    assertThat(found).isNotNull();
    assertThat(found.getRole()).isEqualTo(Role.ADMIN);
    assertThat(found.isActive()).isTrue();
    assertThat(found.isMustChangePassword()).isTrue();
    assertThat(found.getFailedLogins()).isEqualTo(2);
    assertThat(found.getLockedUntil()).isEqualTo(T0.plusMinutes(15));
    assertThat(users.existsByEmail("EDITOR@EXAMPLE.ORG").block()).isTrue();
    assertThat(users.findByEmail("nobody@example.org").block()).isNull();
    assertThat(users.count().block()).isEqualTo(1);
  }

  @Test
  void revokingAllTokensOfAUserLeavesOtherUsersAndAlreadyRevokedTokensAlone() {
    long a = users.save(Fixtures.user("a@example.org")).block().getId();
    long b = users.save(Fixtures.user("b@example.org")).block().getId();
    tokens.save(token(a, "a1".repeat(32), T0.plusDays(7))).block();
    tokens.save(token(a, "a2".repeat(32), T0.plusDays(7))).block();
    RefreshToken already = token(a, "a3".repeat(32), T0.plusDays(7));
    already.setRevokedAt(T0.plusMinutes(1));
    tokens.save(already).block();
    tokens.save(token(b, "b1".repeat(32), T0.plusDays(7))).block();

    assertThat(tokens.revokeAllForUser(a, T0.plusHours(1)).block()).as("only the two active tokens").isEqualTo(2);

    assertThat(tokens.findByTokenHash("a1".repeat(32)).block().getRevokedAt()).isEqualTo(T0.plusHours(1));
    assertThat(tokens.findByTokenHash("a3".repeat(32)).block().getRevokedAt()).as("keeps its first revocation time").isEqualTo(T0.plusMinutes(1));
    assertThat(tokens.findByTokenHash("b1".repeat(32)).block().getRevokedAt()).isNull();
    assertThat(tokens.findByTokenHash("unknown".repeat(9) + "x").block()).isNull();
  }

  @Test
  void expiredTokensCanBeDeleted() {
    long a = users.save(Fixtures.user("exp@example.org")).block().getId();
    tokens.save(token(a, "e1".repeat(32), T0.minusDays(1))).block();
    tokens.save(token(a, "e2".repeat(32), T0.plusDays(1))).block();

    assertThat(tokens.deleteExpiredBefore(T0).block()).isEqualTo(1);
    assertThat(tokens.count().block()).isEqualTo(1);
  }

  @Test
  void auditRowsAreListedNewestFirstPerEntity() {
    audit.save(entry(1L, "UPDATE", "PAGE", 7L, "first")).block();
    audit.save(entry(1L, "PUBLISH", "PAGE", 7L, "second")).block();
    audit.save(entry(2L, "UPDATE", "PAGE", 8L, "other page")).block();
    audit.save(entry(null, "LOGIN_FAILED", "USER", null, "unknown email")).block();

    assertThat(audit.findByEntityTypeAndEntityIdOrderByIdDesc("PAGE", 7L).map(AuditLog::getDetail).collectList().block())
        .containsExactly("second", "first");
    assertThat(audit.findAll().filter(a -> a.getUserId() == null).count().block()).isEqualTo(1);
  }

  private AuditLog entry(Long userId, String action, String type, Long id, String detail) {
    AuditLog e = new AuditLog();
    e.setUserId(userId);
    e.setAction(action);
    e.setEntityType(type);
    e.setEntityId(id);
    e.setDetail(detail);
    e.setCreatedAt(T0);
    return e;
  }
}
