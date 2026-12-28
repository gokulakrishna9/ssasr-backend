package com.ssasr.cms.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.ssasr.cms.common.config.SsasrProperties;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Service;

/**
 * Access tokens: HS256 JWTs, 15 minutes. Claims: {@code sub} (user id), {@code role}, {@code jti},
 * {@code iss}, and {@code pwd_change=true} while the user must change the password before doing anything else.
 */
@Service
public class JwtService {

  public static final String ISSUER = "ssasr-backend";
  public static final String ROLE_CLAIM = "role";
  public static final String PASSWORD_CHANGE_CLAIM = "pwd_change";

  private final byte[] secret;
  private final MACSigner signer;
  private final Clock clock;
  private final Duration accessTtl;

  public JwtService(SsasrProperties properties, Clock clock) {
    String configured = properties.jwt().secret();
    this.secret = configured == null ? new byte[0] : configured.getBytes(StandardCharsets.UTF_8);
    if (secret.length < 32) {
      throw new IllegalStateException("SSASR_JWT_SECRET must be set and at least 32 bytes long");
    }
    try {
      this.signer = new MACSigner(secret);
    } catch (JOSEException e) {
      throw new IllegalStateException("The JWT secret cannot be used for HS256", e);
    }
    this.clock = clock;
    this.accessTtl = properties.jwt().accessTtl();
  }

  public Duration accessTtl() {
    return accessTtl;
  }

  public String createAccessToken(AppUser user) {
    Instant now = clock.instant();
    JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
        .issuer(ISSUER)
        .subject(String.valueOf(user.getId()))
        .claim(ROLE_CLAIM, user.getRole().name())
        .jwtID(UUID.randomUUID().toString())
        .issueTime(Date.from(now))
        .expirationTime(Date.from(now.plus(accessTtl)));
    if (user.isMustChangePassword()) {
      claims.claim(PASSWORD_CHANGE_CLAIM, true);
    }
    SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims.build());
    try {
      jwt.sign(signer);
    } catch (JOSEException e) {
      throw new IllegalStateException("Could not sign the access token", e);
    }
    return jwt.serialize();
  }

  /** Accepts only HS256 tokens with our issuer that have not expired. */
  public ReactiveJwtDecoder decoder() {
    NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder
        .withSecretKey(new SecretKeySpec(secret, "HmacSHA256"))
        .macAlgorithm(MacAlgorithm.HS256)
        .build();
    OAuth2TokenValidator<Jwt> validator = JwtValidators.createDefaultWithIssuer(ISSUER);
    decoder.setJwtValidator(validator);
    return decoder;
  }
}
