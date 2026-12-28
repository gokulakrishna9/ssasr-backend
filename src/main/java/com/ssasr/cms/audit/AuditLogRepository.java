package com.ssasr.cms.audit;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

public interface AuditLogRepository extends ReactiveCrudRepository<AuditLog, Long> {

  Flux<AuditLog> findByEntityTypeAndEntityIdOrderByIdDesc(String entityType, Long entityId);
}
