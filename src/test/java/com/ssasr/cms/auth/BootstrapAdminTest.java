package com.ssasr.cms.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.testsupport.ApiTest;
import com.ssasr.cms.testsupport.TestProps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/** The first ADMIN (Requirement 4.8). */
class BootstrapAdminTest extends ApiTest {

  @Autowired AuditService audit;

  private ListAppender<ILoggingEvent> logs;
  private Logger logger;

  @BeforeEach
  void captureLogs() {
    logger = (Logger) LoggerFactory.getLogger(BootstrapAdmin.class);
    logs = new ListAppender<>();
    logs.start();
    logger.addAppender(logs);
  }

  @AfterEach
  void releaseLogs() {
    logger.detachAppender(logs);
  }

  private BootstrapAdmin bootstrap(String email, String password) {
    return new BootstrapAdmin(users, passwords, audit, TestProps.with(TestProps.SECRET, 4, email, password), clock);
  }

  @Test
  void createsTheAdminWhenTheTableIsEmptyAndBothVariablesAreSet() {
    bootstrap("Owner@Example.org", "first-password-123").ensureAdmin().block();

    AppUser admin = users.findByEmail("owner@example.org").block();
    assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
    assertThat(admin.isActive()).isTrue();
    assertThat(admin.isMustChangePassword()).isTrue();
    assertThat(admin.getDisplayName()).isEqualTo("Administrator");
    assertThat(admin.getPasswordHash()).startsWith("$2").doesNotContain("first-password-123");
    assertThat(passwords.matches("first-password-123", admin.getPasswordHash()).block()).isTrue();
    assertThat(users.count().block()).isEqualTo(1);

    assertThat(auditRows()).extracting(AuditLog::getAction).containsExactly(AuditActions.BOOTSTRAP_ADMIN);
    assertThat(auditRows().get(0).getDetail()).doesNotContain("first-password-123").doesNotContain("Owner@Example.org");
  }

  @Test
  void theCreatedAdminCanSignInButMustChangeThePasswordFirst() {
    bootstrap("owner@example.org", "first-password-123").ensureAdmin().block();
    var in = loginOk("owner@example.org", "first-password-123").getResponseBody();
    assertThat(in.get("mustChangePassword").asBoolean()).isTrue();
    authed("GET", "/api/v1/admin/users", in.get("accessToken").asString()).exchange().expectStatus().isForbidden();
  }

  @Test
  void logsTheCreationWithoutThePasswordOrTheFullEmail() {
    bootstrap("owner@example.org", "first-password-123").ensureAdmin().block();
    assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage)
        .anySatisfy(m -> assertThat(m).contains("o***@example.org").doesNotContain("first-password-123").doesNotContain("owner@example.org"));
  }

  @Test
  void createsNothingAndWarnsWhenTheVariablesAreNotSet() {
    for (String[] unset : new String[][] {{null, null}, {"", ""}, {"owner@example.org", null}, {null, "first-password-123"}, {"  ", "  "}}) {
      bootstrap(unset[0], unset[1]).ensureAdmin().block();
    }
    assertThat(users.count().block()).isZero();
    assertThat(logs.list).filteredOn(e -> e.getLevel() == Level.WARN).hasSize(5)
        .allSatisfy(e -> assertThat(e.getFormattedMessage()).contains("Nobody can sign in"));
  }

  @Test
  void doesNothingWhenUsersAlreadyExist() {
    newUser("existing@example.org", Role.EDITOR);
    // Even an invalid password is not looked at: the variables only matter on the very first start.
    bootstrap("owner@example.org", "short").ensureAdmin().block();
    assertThat(users.count().block()).isEqualTo(1);
    assertThat(users.findByEmail("owner@example.org").block()).isNull();
    assertThat(logs.list).isEmpty();
  }

  @Test
  void runningTwiceCreatesOnlyOneAdmin() {
    BootstrapAdmin once = bootstrap("owner@example.org", "first-password-123");
    once.ensureAdmin().block();
    once.ensureAdmin().block();
    assertThat(users.count().block()).isEqualTo(1);
  }

  @Test
  void refusesToStartWithABadEmailOrAWeakPasswordAndNeverShowsThePassword() {
    assertThatThrownBy(() -> bootstrap("not-an-email", "first-password-123").ensureAdmin().block())
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("SSASR_BOOTSTRAP_ADMIN_EMAIL");
    assertThatThrownBy(() -> bootstrap("owner@example.org", "short").ensureAdmin().block())
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("SSASR_BOOTSTRAP_ADMIN_PASSWORD")
        .hasMessageNotContaining("short");
    assertThatThrownBy(() -> bootstrap("owner@example.org", "x".repeat(73)).ensureAdmin().block())
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("72 bytes");
    assertThat(users.count().block()).isZero();
  }

  @Test
  void theRunnerThatStartsWithTheApplicationIsHarmlessHere() {
    // The test context has no bootstrap variables, so the runner created nothing and the table is only what tests add.
    assertThat(users.count().block()).isZero();
  }
}
