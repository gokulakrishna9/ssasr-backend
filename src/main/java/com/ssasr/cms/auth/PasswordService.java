package com.ssasr.cms.auth;

import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.common.error.InvalidRequestException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Password rules and BCrypt hashing (Requirement 4.4). Hashing is CPU-bound, so it runs on
 * {@code Schedulers.boundedElastic()} and never on an event-loop thread.
 */
@Service
public class PasswordService {

  public static final int MIN_LENGTH = 12;
  /** BCrypt ignores everything after 72 bytes, so a longer password would be silently shortened. */
  public static final int MAX_BYTES = 72;

  /** No 0/O, 1/l/I: a temporary password is read from a screen and typed. */
  private static final String TEMP_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
  private static final int TEMP_LENGTH = 16;

  private final BCryptPasswordEncoder encoder;
  private final SecureRandom random = new SecureRandom();
  /** A real hash that matches nothing, checked when the email is unknown so that the response time is the same. */
  private final String dummyHash;

  public PasswordService(SsasrProperties properties) {
    this.encoder = new BCryptPasswordEncoder(properties.security().bcryptStrength());
    this.dummyHash = encoder.encode(UUID.randomUUID().toString());
  }

  public Mono<String> encode(String rawPassword) {
    return Mono.fromCallable(() -> encoder.encode(rawPassword)).subscribeOn(Schedulers.boundedElastic());
  }

  public Mono<Boolean> matches(String rawPassword, String hash) {
    if (rawPassword == null || tooLong(rawPassword)) {
      return Mono.just(false);
    }
    return Mono.fromCallable(() -> encoder.matches(rawPassword, hash)).subscribeOn(Schedulers.boundedElastic());
  }

  /** Spends the same time as a real check and always answers false. */
  public Mono<Boolean> matchesNothing(String rawPassword) {
    return matches(rawPassword, dummyHash).thenReturn(false);
  }

  /** Throws a 400 for {@code field} when the password breaks the rules. */
  public void validate(String field, String rawPassword) {
    if (rawPassword == null || rawPassword.length() < MIN_LENGTH) {
      throw InvalidRequestException.of(field, "must be at least " + MIN_LENGTH + " characters");
    }
    if (tooLong(rawPassword)) {
      throw InvalidRequestException.of(field, "must be at most " + MAX_BYTES + " bytes long");
    }
  }

  /** A random password for a new or reset account. The user must change it at the first login. */
  public String generateTemporary() {
    StringBuilder sb = new StringBuilder(TEMP_LENGTH);
    for (int i = 0; i < TEMP_LENGTH; i++) {
      sb.append(TEMP_ALPHABET.charAt(random.nextInt(TEMP_ALPHABET.length())));
    }
    return sb.toString();
  }

  private static boolean tooLong(String rawPassword) {
    return rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES;
  }
}
