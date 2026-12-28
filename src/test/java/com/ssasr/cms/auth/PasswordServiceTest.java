package com.ssasr.cms.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.testsupport.TestProps;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PasswordServiceTest {

  private final PasswordService passwords = new PasswordService(TestProps.defaults());

  @Test
  void hashesAreBcryptSaltedAndVerifiable() {
    String a = passwords.encode("correct-horse-battery").block();
    String b = passwords.encode("correct-horse-battery").block();
    assertThat(a).startsWith("$2").isNotEqualTo(b).doesNotContain("correct-horse");
    assertThat(passwords.matches("correct-horse-battery", a).block()).isTrue();
    assertThat(passwords.matches("correct-horse-batterY", a).block()).isFalse();
    assertThat(passwords.matches("", a).block()).isFalse();
    assertThat(passwords.matches(null, a).block()).isFalse();
  }

  @Test
  void theCostComesFromTheSettings() {
    String hash = passwords.encode("correct-horse-battery").block();
    assertThat(hash).startsWith("$2a$04$").as("test settings use cost 4");
    String production = new PasswordService(TestProps.with(TestProps.SECRET, 12, null, null)).encode("correct-horse-battery").block();
    assertThat(production).startsWith("$2a$12$");
  }

  @Test
  void aPasswordOverSeventyTwoBytesNeverMatchesInsteadOfBeingSilentlyShortened() {
    String hash = passwords.encode("a".repeat(72)).block();
    assertThat(passwords.matches("a".repeat(72), hash).block()).isTrue();
    assertThat(passwords.matches("a".repeat(73), hash).block()).isFalse();
  }

  @Test
  void theDummyCheckAlwaysFails() {
    assertThat(passwords.matchesNothing("anything-at-all-12").block()).isFalse();
    assertThat(passwords.matchesNothing("").block()).isFalse();
  }

  @Test
  void validateEnforcesLengthInCharactersAndBytes() {
    assertThatCode(() -> passwords.validate("p", "x".repeat(12))).doesNotThrowAnyException();
    assertThatCode(() -> passwords.validate("p", "x".repeat(72))).doesNotThrowAnyException();
    assertThatThrownBy(() -> passwords.validate("p", "x".repeat(11))).isInstanceOf(InvalidRequestException.class)
        .satisfies(e -> assertThat(((InvalidRequestException) e).errors().get(0).field()).isEqualTo("p"));
    assertThatThrownBy(() -> passwords.validate("p", null)).isInstanceOf(InvalidRequestException.class);
    assertThatThrownBy(() -> passwords.validate("p", "x".repeat(73))).isInstanceOf(InvalidRequestException.class);
    // 36 two-byte characters are 72 bytes (allowed), 37 are 74 (too long).
    assertThatCode(() -> passwords.validate("p", "\u00e9".repeat(36))).doesNotThrowAnyException();
    assertThatThrownBy(() -> passwords.validate("p", "\u00e9".repeat(37))).isInstanceOf(InvalidRequestException.class);
  }

  @Test
  void temporaryPasswordsAreLongRandomAndEasyToRead() {
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < 500; i++) {
      String p = passwords.generateTemporary();
      assertThat(p).hasSize(16).matches("[A-HJ-NP-Za-km-z2-9]+"); // no 0, O, 1, I, l
      assertThatCode(() -> passwords.validate("p", p)).as("meets the policy").doesNotThrowAnyException();
      seen.add(p);
    }
    assertThat(seen).hasSize(500);
  }
}
