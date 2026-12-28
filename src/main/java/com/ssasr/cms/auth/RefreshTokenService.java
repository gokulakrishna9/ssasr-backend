package com.ssasr.cms.auth;

import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.common.time.Times;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Refresh tokens (Requirement 4.1): 32 random bytes, Base64URL, only the SHA-256 is stored. A token works
 * once: presenting it revokes it and the caller gets a new one (rotation). Presenting a token that was already
 * used or revoked means it may have been stolen, so every token of that user is revoked.
 */
@Service
public class RefreshTokenService {

  /** What presenting a token led to. */
  public sealed interface Rotation {
    /** The token was valid and is now revoked; the caller issues the next one for this user. */
    record Accepted(long userId) implements Rotation {}

    /** The token was unknown, expired, or already used. {@code reused} is true when its owner's sessions were revoked. */
    record Rejected(boolean reused, Long userId) implements Rotation {}
  }

  /** A freshly issued token: the raw value goes to the client once and is never stored. */
  public record Issued(String rawToken, Duration maxAge) {}

  /** The decision for a stored token at a given time. Pure, so it can be tested on its own. */
  public enum Decision { ACCEPT, REUSED, EXPIRED }

  private final RefreshTokenRepository repository;
  private final Clock clock;
  private final Duration ttl;
  private final SecureRandom random = new SecureRandom();

  public RefreshTokenService(RefreshTokenRepository repository, Clock clock, SsasrProperties properties) {
    this.repository = repository;
    this.clock = clock;
    this.ttl = properties.jwt().refreshTtl();
  }

  public Mono<Issued> issue(long userId) {
    return Mono.defer(() -> {
      byte[] bytes = new byte[32];
      random.nextBytes(bytes);
      String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
      LocalDateTime now = Times.now(clock);
      RefreshToken token = new RefreshToken();
      token.setUserId(userId);
      token.setTokenHash(hash(raw));
      token.setCreatedAt(now);
      token.setExpiresAt(now.plus(ttl));
      return repository.save(token).thenReturn(new Issued(raw, ttl));
    });
  }

  /**
   * Presents a token. If it is valid it is revoked in the same step (one atomic UPDATE), so two requests with
   * the same token cannot both succeed.
   */
  public Mono<Rotation> rotate(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      return Mono.just(new Rotation.Rejected(false, null));
    }
    return repository.findByTokenHash(hash(rawToken))
        .flatMap(token -> {
          LocalDateTime now = Times.now(clock);
          return switch (decide(token, now)) {
            case EXPIRED -> Mono.<Rotation>just(new Rotation.Rejected(false, token.getUserId()));
            case REUSED -> revokeEverything(token.getUserId(), now);
            case ACCEPT -> repository.revokeIfActive(token.getId(), now).flatMap(changed ->
                changed == 1 ? Mono.<Rotation>just(new Rotation.Accepted(token.getUserId())) : revokeEverything(token.getUserId(), now));
          };
        })
        .defaultIfEmpty(new Rotation.Rejected(false, null));
  }

  /** Logout: revokes this token if it is still usable. Unknown or used tokens are ignored. */
  public Mono<Void> revoke(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      return Mono.empty();
    }
    return repository.findByTokenHash(hash(rawToken))
        .flatMap(token -> repository.revokeIfActive(token.getId(), Times.now(clock)))
        .then();
  }

  public Mono<Void> revokeAll(long userId) {
    return repository.revokeAllForUser(userId, Times.now(clock)).then();
  }

  public static Decision decide(RefreshToken token, LocalDateTime now) {
    if (token.getRevokedAt() != null) {
      return Decision.REUSED;
    }
    return token.getExpiresAt().isAfter(now) ? Decision.ACCEPT : Decision.EXPIRED;
  }

  private Mono<Rotation> revokeEverything(long userId, LocalDateTime now) {
    return repository.revokeAllForUser(userId, now).thenReturn(new Rotation.Rejected(true, userId));
  }

  static String hash(String rawToken) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
