package com.ssasr.cms.audit;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.testsupport.ApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AuditServiceTest extends ApiTest {

  @Autowired AuditService audit;

  @Test
  void recordsWhoDidWhatToWhichRecord() {
    audit.record(7L, AuditActions.PUBLISH, AuditActions.PAGE, 12L, "published").block();

    AuditLog row = auditRows().get(0);
    assertThat(row.getUserId()).isEqualTo(7L);
    assertThat(row.getAction()).isEqualTo("PUBLISH");
    assertThat(row.getEntityType()).isEqualTo("PAGE");
    assertThat(row.getEntityId()).isEqualTo(12L);
    assertThat(row.getDetail()).isEqualTo("published");
    assertThat(row.getCreatedAt()).isEqualTo(java.time.LocalDateTime.ofInstant(clock.instant(), java.time.ZoneOffset.UTC).truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
  }

  @Test
  void anAnonymousActionAndAMissingDetailAreAllowed() {
    audit.record(null, AuditActions.LOGIN_FAILED, AuditActions.USER, null, null).block();
    AuditLog row = auditRows().get(0);
    assertThat(row.getUserId()).isNull();
    assertThat(row.getEntityId()).isNull();
    assertThat(row.getDetail()).isNull();
  }

  @Test
  void aLongDetailIsCutToTheColumnSize() {
    audit.record(1L, AuditActions.UPDATE, AuditActions.PAGE, 1L, "x".repeat(5000)).block();
    String detail = auditRows().get(0).getDetail();
    assertThat(detail).hasSize(AuditService.MAX_DETAIL).endsWith("...");
  }

  @Test
  void truncateKeepsShortTextAndNull() {
    assertThat(AuditService.truncate(null)).isNull();
    assertThat(AuditService.truncate("short")).isEqualTo("short");
    assertThat(AuditService.truncate("x".repeat(AuditService.MAX_DETAIL))).hasSize(AuditService.MAX_DETAIL).doesNotEndWith("...");
  }
}
