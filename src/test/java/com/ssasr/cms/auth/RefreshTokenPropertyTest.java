package com.ssasr.cms.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ssasr.cms.testsupport.MutableClock;
import com.ssasr.cms.testsupport.TestProps;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import reactor.core.publisher.Mono;

/**
 * Feature: ssasr-backend, Property 1: A refresh token is accepted at most once, and reuse revokes the
 * user's tokens. Validates Requirement 4.1.
 *
 * <p>Random scripts of "issue a token", "present a token" (any token seen so far, used or not) and "wait"
 * are run against {@link RefreshTokenService} on an in-memory stand-in for the repository whose
 * {@code revokeIfActive} is atomic, as the SQL UPDATE is. A small model says what each step must give.
 */
class RefreshTokenPropertyTest {

  sealed interface Step {}

  record Issue(int user) implements Step {}

  record Present(int token) implements Step {}

  record Wait(int hours) implements Step {}

  /** The model: one record per token ever issued. */
  private static final class Tok {
    final String raw;
    final int user;
    final Instant expires;
    boolean revoked;

    Tok(String raw, int user, Instant expires) {
      this.raw = raw;
      this.user = user;
      this.expires = expires;
    }
  }

  /** The repository in memory. Methods are synchronized, so each is atomic like one SQL statement. */
  private static final class Store {
    final Map<Long, RefreshToken> rows = new LinkedHashMap<>();
    final AtomicLong ids = new AtomicLong();

    synchronized RefreshToken save(RefreshToken t) {
      if (t.getId() == null) {
        t.setId(ids.incrementAndGet());
      }
      rows.put(t.getId(), t);
      return t;
    }

    synchronized RefreshToken byHash(String hash) {
      return rows.values().stream().filter(r -> r.getTokenHash().equals(hash)).findFirst().orElse(null);
    }

    synchronized int revokeIfActive(long id, LocalDateTime now) {
      RefreshToken t = rows.get(id);
      if (t != null && t.getRevokedAt() == null && t.getExpiresAt().isAfter(now)) {
        t.setRevokedAt(now);
        return 1;
      }
      return 0;
    }

    synchronized int revokeAll(long userId, LocalDateTime now) {
      int n = 0;
      for (RefreshToken t : rows.values()) {
        if (t.getUserId() == userId && t.getRevokedAt() == null) {
          t.setRevokedAt(now);
          n++;
        }
      }
      return n;
    }
  }

  private static RefreshTokenRepository fake(Store store) {
    RefreshTokenRepository repo = mock(RefreshTokenRepository.class);
    when(repo.save(any(RefreshToken.class))).thenAnswer(i -> Mono.just(store.save(i.getArgument(0))));
    when(repo.findByTokenHash(anyString())).thenAnswer(i -> Mono.justOrEmpty(store.byHash(i.getArgument(0))));
    when(repo.revokeIfActive(anyLong(), any(LocalDateTime.class))).thenAnswer(i -> Mono.just(store.revokeIfActive(i.getArgument(0), i.getArgument(1))));
    when(repo.revokeAllForUser(anyLong(), any(LocalDateTime.class))).thenAnswer(i -> Mono.just(store.revokeAll(i.getArgument(0), i.getArgument(1))));
    return repo;
  }

  @Provide
  Arbitrary<List<Step>> scripts() {
    Arbitrary<Step> issue = Arbitraries.integers().between(0, 2).map(Issue::new);
    Arbitrary<Step> present = Arbitraries.integers().between(0, 1000).map(Present::new);
    Arbitrary<Step> wait = Arbitraries.integers().between(1, 60).map(Wait::new);
    return Arbitraries.frequencyOf(
        net.jqwik.api.Tuple.of(3, issue), net.jqwik.api.Tuple.of(6, present), net.jqwik.api.Tuple.of(1, wait))
        .list().ofMinSize(1).ofMaxSize(40);
  }

  @Property(tries = 300)
  void aTokenWorksAtMostOnceAndReuseRevokesTheUsersTokens(@ForAll("scripts") List<Step> script) {
    MutableClock clock = new MutableClock(Instant.parse("2026-12-27T10:00:00Z"));
    Store store = new Store();
    RefreshTokenService service = new RefreshTokenService(fake(store), clock, TestProps.defaults());
    Duration ttl = Duration.ofDays(7);

    List<Tok> model = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    Map<String, Integer> accepted = new LinkedHashMap<>();

    for (Step step : script) {
      switch (step) {
        case Issue issue -> {
          var issued = service.issue(issue.user()).block();
          assertThat(seen.add(issued.rawToken())).as("every token is new").isTrue();
          assertThat(issued.rawToken()).hasSize(43);
          model.add(new Tok(issued.rawToken(), issue.user(), clock.instant().plus(ttl)));
        }
        case Wait wait -> clock.advance(Duration.ofHours(wait.hours()));
        case Present present -> {
          if (model.isEmpty()) {
            continue;
          }
          Tok tok = model.get(present.token() % model.size());
          var outcome = service.rotate(tok.raw).block();
          boolean expired = !tok.expires.isAfter(clock.instant());

          if (tok.revoked) {
            // Used (or revoked) before: rejected as reuse, and every token of that user is revoked.
            assertThat(outcome).isEqualTo(new RefreshTokenService.Rotation.Rejected(true, (long) tok.user));
            model.stream().filter(t -> t.user == tok.user).forEach(t -> t.revoked = true);
          } else if (expired) {
            assertThat(outcome).isEqualTo(new RefreshTokenService.Rotation.Rejected(false, (long) tok.user));
          } else {
            assertThat(outcome).isEqualTo(new RefreshTokenService.Rotation.Accepted(tok.user + 0L));
            tok.revoked = true;
            accepted.merge(tok.raw, 1, Integer::sum);
            // The caller then issues the next token for the user, as AuthService does.
            var next = service.issue(tok.user).block();
            assertThat(seen.add(next.rawToken())).isTrue();
            model.add(new Tok(next.rawToken(), tok.user, clock.instant().plus(ttl)));
          }
        }
      }
      assertThat(accepted.values()).as("a token is accepted at most once").allMatch(n -> n == 1);
    }

    // The stored state matches the model: a row is revoked exactly when the model says so.
    for (Tok tok : model) {
      RefreshToken row = store.byHash(RefreshTokenService.hash(tok.raw));
      assertThat(row.getRevokedAt() != null).as("token of user %d, revoked in the model: %s", tok.user, tok.revoked).isEqualTo(tok.revoked);
    }
  }

  @Property(tries = 200)
  void theDecisionDependsOnlyOnRevocationAndExpiry(
      @ForAll boolean revoked, @ForAll @IntRange(min = -100, max = 100) int hoursUntilExpiry) {
    LocalDateTime now = LocalDateTime.of(2026, 12, 27, 10, 0);
    RefreshToken token = new RefreshToken();
    token.setExpiresAt(now.plusHours(hoursUntilExpiry));
    token.setRevokedAt(revoked ? now.minusMinutes(1) : null);

    RefreshTokenService.Decision decision = RefreshTokenService.decide(token, now);

    if (revoked) {
      assertThat(decision).isEqualTo(RefreshTokenService.Decision.REUSED);
    } else if (hoursUntilExpiry > 0) {
      assertThat(decision).isEqualTo(RefreshTokenService.Decision.ACCEPT);
    } else {
      assertThat(decision).as("a token that expires exactly now is expired").isEqualTo(RefreshTokenService.Decision.EXPIRED);
    }
  }
}
