package com.ssasr.cms.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.testsupport.MutableClock;
import com.ssasr.cms.testsupport.TestProps;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtServiceTest {

  private final MutableClock clock = new MutableClock(Instant.now());
  private final JwtService jwt = new JwtService(TestProps.defaults(), clock);

  private static AppUser user(Role role, boolean mustChange) {
    AppUser u = new AppUser();
    u.setId(42L);
    u.setRole(role);
    u.setMustChangePassword(mustChange);
    return u;
  }

  private Jwt decode(String token) {
    return jwt.decoder().decode(token).block();
  }

  @Test
  void aTokenRoundTripsThroughTheDecoder() {
    Jwt decoded = decode(jwt.createAccessToken(user(Role.ADMIN, false)));
    assertThat(decoded.getSubject()).isEqualTo("42");
    assertThat(decoded.getClaimAsString("role")).isEqualTo("ADMIN");
    assertThat(decoded.getClaimAsString("iss")).isEqualTo("ssasr-backend");
    assertThat(decoded.getId()).isNotBlank();
    assertThat(decoded.hasClaim("pwd_change")).isFalse();
    assertThat(Duration.between(decoded.getIssuedAt(), decoded.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
  }

  @Test
  void aTokenForAUserWhoMustChangeThePasswordSaysSo() {
    assertThat(decode(jwt.createAccessToken(user(Role.EDITOR, true))).getClaimAsBoolean("pwd_change")).isTrue();
  }

  @Test
  void everyTokenHasItsOwnId() {
    AppUser u = user(Role.EDITOR, false);
    assertThat(decode(jwt.createAccessToken(u)).getId()).isNotEqualTo(decode(jwt.createAccessToken(u)).getId());
  }

  @Test
  void anExpiredTokenIsRejected() {
    clock.set(Instant.now().minus(Duration.ofHours(1)));
    String old = jwt.createAccessToken(user(Role.EDITOR, false));
    assertThatThrownBy(() -> decode(old)).isInstanceOf(JwtException.class);
  }

  @Test
  void aTokenFromAnotherServiceWithAnotherSecretIsRejected() {
    JwtService other = new JwtService(TestProps.with("another-secret-of-more-than-32-bytes-0123456789", 4, null, null), clock);
    assertThatThrownBy(() -> decode(other.createAccessToken(user(Role.ADMIN, false)))).isInstanceOf(JwtException.class);
  }

  @Test
  void aMissingOrShortSecretStopsTheApplication() {
    for (String secret : new String[] {null, "", "too-short", "x".repeat(31)}) {
      assertThatThrownBy(() -> new JwtService(TestProps.with(secret, 4, null, null), clock))
          .isInstanceOf(IllegalStateException.class).hasMessageContaining("SSASR_JWT_SECRET");
    }
    new JwtService(TestProps.with("x".repeat(32), 4, null, null), clock); // exactly 32 bytes is fine
  }
}
