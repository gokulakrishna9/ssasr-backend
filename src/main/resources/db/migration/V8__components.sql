-- Component sections (layout spec, Requirement 11). A section is either TEXT (a TipTap body, as before) or a
-- COMPONENT: a registered type (for example CAROUSEL) with its configuration as JSON. The type is a name, not an
-- ENUM, so a new type needs no migration (Requirement 11.2). The kind is fixed when the section is created.
ALTER TABLE page_section
  ADD COLUMN kind ENUM('TEXT','COMPONENT') NOT NULL DEFAULT 'TEXT' AFTER sort_order,
  ADD COLUMN component_type VARCHAR(40) NULL AFTER body,
  ADD COLUMN component_config MEDIUMTEXT NULL AFTER component_type,
  MODIFY body MEDIUMTEXT NULL;

ALTER TABLE page_section DROP CHECK ck_section_body;

ALTER TABLE page_section
  ADD CONSTRAINT ck_section_content CHECK (
    (kind = 'TEXT' AND body IS NOT NULL AND JSON_VALID(body) AND component_type IS NULL AND component_config IS NULL)
    OR (kind = 'COMPONENT' AND body IS NULL AND component_type IS NOT NULL AND component_config IS NOT NULL
        AND JSON_VALID(component_config)));
