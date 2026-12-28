package com.ssasr.cms.testsupport;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** Builds access tokens by hand, including broken ones, to check what the decoder and the rules accept. */
public final class TestTokens {

  private TestTokens() {}

  /** A builder with valid defaults; change what the test is about. */
  public static final class Spec {
    String secret = MySqlIntegrationTest.TEST_JWT_SECRET;
    String issuer = "ssasr-backend";
    String subject = "1";
    String role = "EDITOR";
    boolean passwordChange = false;
    Instant issuedAt = Instant.now();
    Instant expires = Instant.now().plus(Duration.ofMinutes(15));
    JWSAlgorithm algorithm = JWSAlgorithm.HS256;

    public Spec secret(String v) { secret = v; return this; }
    public Spec issuer(String v) { issuer = v; return this; }
    public Spec subject(String v) { subject = v; return this; }
    public Spec role(String v) { role = v; return this; }
    public Spec passwordChange(boolean v) { passwordChange = v; return this; }
    public Spec expiredMinutesAgo(long minutes) {
      issuedAt = Instant.now().minus(Duration.ofMinutes(minutes + 15));
      expires = Instant.now().minus(Duration.ofMinutes(minutes));
      return this;
    }
    public Spec algorithm(JWSAlgorithm v) { algorithm = v; return this; }

    private JWTClaimsSet claims() {
      JWTClaimsSet.Builder b = new JWTClaimsSet.Builder()
          .issuer(issuer).subject(subject).claim("role", role).jwtID(UUID.randomUUID().toString())
          .issueTime(Date.from(issuedAt)).expirationTime(Date.from(expires));
      if (passwordChange) {
        b.claim("pwd_change", true);
      }
      return b.build();
    }

    /** Signed with {@link #algorithm}. HS512 needs a 64-byte key, so the secret is repeated when needed. */
    public String signed() {
      try {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (algorithm.equals(JWSAlgorithm.HS512) && key.length < 64) {
          key = (secret + secret).getBytes(StandardCharsets.UTF_8);
        }
        SignedJWT jwt = new SignedJWT(new JWSHeader(algorithm), claims());
        jwt.sign(new MACSigner(key));
        return jwt.serialize();
      } catch (Exception e) {
        throw new IllegalStateException(e);
      }
    }

    /** {@code alg: none}: a token with no signature at all. */
    public String unsigned() {
      return new PlainJWT(claims()).serialize();
    }
  }

  public static Spec token() {
    return new Spec();
  }
}
