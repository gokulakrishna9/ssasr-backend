package com.ssasr.cms.audit;

import com.ssasr.cms.common.time.Times;
import java.time.Clock;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Writes the audit trail (Requirement 4.9). Callers pass short facts such as "role EDITOR -> ADMIN". They must
 * never pass a password, a token, a rich-text body or a full email address ({@code EmailMasker}).
 */
@Service
public class AuditService {

  static final int MAX_DETAIL = 1000;

  private final AuditLogRepository repository;
  private final Clock clock;

  public AuditService(AuditLogRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  /**
   * @param userId   who did it; null when nobody is signed in (a failed login)
   * @param entityId the record concerned; null when there is none
   */
  public Mono<Void> record(Long userId, String action, String entityType, Long entityId, String detail) {
    return Mono.defer(() -> {
      AuditLog entry = new AuditLog();
      entry.setUserId(userId);
      entry.setAction(action);
      entry.setEntityType(entityType);
      entry.setEntityId(entityId);
      entry.setDetail(truncate(detail));
      entry.setCreatedAt(Times.now(clock));
      return repository.save(entry).then();
    });
  }

  static String truncate(String detail) {
    if (detail == null) {
      return null;
    }
    return detail.length() <= MAX_DETAIL ? detail : detail.substring(0, MAX_DETAIL - 3) + "...";
  }
}
