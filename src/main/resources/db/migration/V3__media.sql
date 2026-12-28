-- Uploaded images and the record of which section uses which image.
-- Tables use InnoDB and utf8mb4 (utf8mb4_0900_ai_ci). Timestamps are DATETIME(3) in UTC.

CREATE TABLE media (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  file_name CHAR(40) NOT NULL,             -- generated: 32 hex characters plus extension
  original_name VARCHAR(255) NULL,         -- for display only; never used as a path
  content_type VARCHAR(50) NOT NULL,
  size_bytes INT NOT NULL,
  width INT NULL, height INT NULL,
  alt_text VARCHAR(300) NULL,
  caption VARCHAR(500) NULL,
  credit VARCHAR(200) NULL,
  copyright_cleared BOOLEAN NOT NULL DEFAULT FALSE,
  copyright_note VARCHAR(500) NULL,
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL,
  created_by BIGINT NULL,
  UNIQUE KEY uk_media_file (file_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE section_media (               -- which Media a Section uses; kept in step on each save
  section_id BIGINT NOT NULL,
  media_id BIGINT NOT NULL,
  PRIMARY KEY (section_id, media_id),
  KEY ix_section_media_media (media_id),
  CONSTRAINT fk_sm_section FOREIGN KEY (section_id) REFERENCES page_section(id) ON DELETE CASCADE,
  CONSTRAINT fk_sm_media FOREIGN KEY (media_id) REFERENCES media(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
