-- Pages (and menu groups and links), their tabs and sections. Section bodies are TipTap JSON.
-- Tables use InnoDB and utf8mb4 (utf8mb4_0900_ai_ci). Timestamps are DATETIME(3) in UTC.

CREATE TABLE page (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  site ENUM('MAIN','BIOPHOTON') NOT NULL,
  path VARCHAR(200) NOT NULL,              -- full URL path, e.g. /biophoton/about/history ("/" for Home)
  kind ENUM('CONTENT','GROUP','LINK') NOT NULL DEFAULT 'CONTENT',
  link_target VARCHAR(200) NULL,           -- LINK only: the path the menu entry points to
  parent_id BIGINT NULL,                   -- menu parent
  title VARCHAR(200) NOT NULL,
  menu_label VARCHAR(200) NOT NULL,
  show_in_menu BOOLEAN NOT NULL DEFAULT TRUE,
  sort_order INT NOT NULL DEFAULT 0,
  meta_description VARCHAR(300) NULL,
  state ENUM('DRAFT','PUBLISHED','ARCHIVED') NOT NULL DEFAULT 'DRAFT',
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,         -- also touched when a Section changes (used for ETag)
  updated_by BIGINT NULL,
  UNIQUE KEY uk_page_path (path),
  KEY ix_page_state (state),
  KEY ix_page_parent (parent_id, sort_order),
  CONSTRAINT fk_page_parent FOREIGN KEY (parent_id) REFERENCES page(id),
  CONSTRAINT fk_page_user FOREIGN KEY (updated_by) REFERENCES app_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE page_tab (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  page_id BIGINT NOT NULL,
  slug VARCHAR(60) NOT NULL,               -- shown as ?tab=<slug>; unique within the page
  title VARCHAR(100) NOT NULL,
  sort_order INT NOT NULL,
  visible BOOLEAN NOT NULL DEFAULT TRUE,
  has_code_content BOOLEAN NOT NULL DEFAULT FALSE,  -- the tab also shows code-driven parts
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,
  updated_by BIGINT NULL,
  UNIQUE KEY uk_tab_slug (page_id, slug),
  KEY ix_tab_page (page_id, sort_order),
  CONSTRAINT fk_tab_page FOREIGN KEY (page_id) REFERENCES page(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE page_section (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tab_id BIGINT NOT NULL,
  placement ENUM('TOP','BOTTOM') NOT NULL DEFAULT 'TOP',
  sort_order INT NOT NULL,
  heading VARCHAR(200) NULL,
  body MEDIUMTEXT NOT NULL,                -- TipTap JSON
  visible BOOLEAN NOT NULL DEFAULT TRUE,
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,
  updated_by BIGINT NULL,
  KEY ix_section_tab (tab_id, placement, sort_order),
  CONSTRAINT fk_section_tab FOREIGN KEY (tab_id) REFERENCES page_tab(id) ON DELETE CASCADE,
  CONSTRAINT ck_section_body CHECK (JSON_VALID(body))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
