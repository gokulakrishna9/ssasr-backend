-- Who changed what. Never holds passwords, tokens or section bodies.
-- Tables use InnoDB and utf8mb4 (utf8mb4_0900_ai_ci). Timestamps are DATETIME(3) in UTC.

CREATE TABLE audit_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NULL,                     -- NULL for a failed login by an unknown email
  action VARCHAR(40) NOT NULL,             -- LOGIN, LOGIN_FAILED, CREATE, UPDATE, PUBLISH, ...
  entity_type VARCHAR(30) NOT NULL,
  entity_id BIGINT NULL,
  detail VARCHAR(1000) NULL,               -- never holds passwords, tokens or section bodies
  created_at DATETIME(3) NOT NULL,
  KEY ix_audit_entity (entity_type, entity_id),
  KEY ix_audit_time (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
