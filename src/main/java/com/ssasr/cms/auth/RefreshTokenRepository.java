package com.ssasr.cms.auth;

import java.time.LocalDateTime;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.data.repository.query.Param;
import reactor.core.publisher.Mono;

public interface RefreshTokenRepository extends ReactiveCrudRepository<RefreshToken, Long> {

  Mono<RefreshToken> findByTokenHash(String tokenHash);

  /**
   * Revokes one token if it is still usable. The row count is 1 for exactly one caller, even when two
   * requests present the same token at the same time.
   */
  @Modifying
  @Query("UPDATE refresh_token SET revoked_at = :now WHERE id = :id AND revoked_at IS NULL AND expires_at > :now")
  Mono<Integer> revokeIfActive(@Param("id") Long id, @Param("now") LocalDateTime now);

  /** Used when a revoked token is presented again: all sessions of that user end. */
  @Modifying
  @Query("UPDATE refresh_token SET revoked_at = :now WHERE user_id = :userId AND revoked_at IS NULL")
  Mono<Integer> revokeAllForUser(@Param("userId") Long userId, @Param("now") LocalDateTime now);

  @Modifying
  @Query("DELETE FROM refresh_token WHERE expires_at < :before")
  Mono<Integer> deleteExpiredBefore(@Param("before") LocalDateTime before);
}
