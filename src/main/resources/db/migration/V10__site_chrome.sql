-- The header and footer of the website (layout spec, Requirement 15): one draft and one published copy, each the
-- whole content as JSON checked by the backend's schema. The rows are created by the backend when first needed.
CREATE TABLE site_chrome (
  state ENUM('DRAFT','PUBLISHED') NOT NULL PRIMARY KEY,
  content MEDIUMTEXT NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  updated_at DATETIME(3) NOT NULL,
  updated_by BIGINT NULL,
  CONSTRAINT ck_chrome_content CHECK (JSON_VALID(content)),
  CONSTRAINT fk_chrome_user FOREIGN KEY (updated_by) REFERENCES app_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
