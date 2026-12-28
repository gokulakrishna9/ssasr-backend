package com.ssasr.cms.auth;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.common.time.Times;
import com.ssasr.cms.common.web.EmailMasker;
import java.time.Clock;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Creates the first ADMIN (Requirement 4.8). Runs once at start-up, after Flyway has built the schema. When the
 * user table is empty and {@code SSASR_BOOTSTRAP_ADMIN_EMAIL} and {@code SSASR_BOOTSTRAP_ADMIN_PASSWORD} are set,
 * it creates that account and requires a password change at the first login. When they are not set it creates
 * nothing and logs a warning. When users already exist it does nothing, whatever the variables say.
 */
@Component
@Order(1)
public class BootstrapAdmin implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(BootstrapAdmin.class);
  private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  private final AppUserRepository users;
  private final PasswordService passwords;
  private final AuditService audit;
  private final SsasrProperties.BootstrapAdmin settings;
  private final Clock clock;

  public BootstrapAdmin(AppUserRepository users, PasswordService passwords, AuditService audit, SsasrProperties properties, Clock clock) {
    this.users = users;
    this.passwords = passwords;
    this.audit = audit;
    this.settings = properties.bootstrapAdmin();
    this.clock = clock;
  }

  @Override
  public void run(ApplicationArguments args) {
    ensureAdmin().block();
  }

  public Mono<Void> ensureAdmin() {
    return users.count().flatMap(count -> {
      if (count > 0) {
        return Mono.<Void>empty();
      }
      if (!settings.configured()) {
        LOG.warn("No users exist and SSASR_BOOTSTRAP_ADMIN_EMAIL / SSASR_BOOTSTRAP_ADMIN_PASSWORD are not set. Nobody can sign in until an ADMIN is created.");
        return Mono.<Void>empty();
      }
      return create();
    });
  }

  private Mono<Void> create() {
    String email = settings.email().trim();
    if (!EMAIL.matcher(email).matches()) {
      return Mono.error(new IllegalStateException("SSASR_BOOTSTRAP_ADMIN_EMAIL is not a valid email address"));
    }
    try {
      passwords.validate("SSASR_BOOTSTRAP_ADMIN_PASSWORD", settings.password());
    } catch (RuntimeException e) {
      return Mono.error(new IllegalStateException("SSASR_BOOTSTRAP_ADMIN_PASSWORD must be at least "
          + PasswordService.MIN_LENGTH + " characters and at most " + PasswordService.MAX_BYTES + " bytes"));
    }
    return passwords.encode(settings.password()).flatMap(hash -> {
      AppUser admin = new AppUser();
      admin.setEmail(email);
      admin.setDisplayName("Administrator");
      admin.setRole(Role.ADMIN);
      admin.setPasswordHash(hash);
      admin.setActive(true);
      admin.setMustChangePassword(true);
      admin.setCreatedAt(Times.now(clock));
      return users.save(admin);
    }).flatMap(saved -> {
      LOG.info("Created the first ADMIN account {}. The password must be changed at the first sign-in.", EmailMasker.mask(saved.getEmail()));
      return audit.record(saved.getId(), AuditActions.BOOTSTRAP_ADMIN, AuditActions.USER, saved.getId(), EmailMasker.mask(saved.getEmail()));
    });
  }
}
