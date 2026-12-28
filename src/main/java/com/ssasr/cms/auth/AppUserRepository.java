package com.ssasr.cms.auth;

import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AppUserRepository extends ReactiveCrudRepository<AppUser, Long> {

  /** The email column uses utf8mb4_0900_ai_ci, so the match ignores case and accents. */
  Mono<AppUser> findByEmail(String email);

  Mono<Boolean> existsByEmail(String email);

  /** Locks the row until the surrounding transaction ends. Used to count failed logins without losing updates. */
  @Query("SELECT * FROM app_user WHERE id = :id FOR UPDATE")
  Mono<AppUser> findByIdForUpdate(@Param("id") Long id);

  /** A successful login clears the failure count. A targeted UPDATE, so it cannot overwrite a role change made at the same moment. */
  @Modifying
  @Query("UPDATE app_user SET failed_logins = 0, locked_until = NULL WHERE id = :id")
  Mono<Integer> resetFailures(@Param("id") Long id);

  Mono<Long> countByRoleAndActive(Role role, boolean active);

  Flux<AppUser> findAllBy(Pageable pageable);
}
