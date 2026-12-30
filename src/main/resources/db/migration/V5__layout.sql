-- Section layout and tab bar style (spec ssasr-single-image-and-layout, Requirement 8).
-- The defaults are today's look: every section full width at every screen size, on its own row, without a card,
-- and the standard tab bar. Existing content therefore does not change until an Editor changes it.
ALTER TABLE page_section
  ADD COLUMN w_xs TINYINT NOT NULL DEFAULT 12,
  ADD COLUMN w_sm TINYINT NOT NULL DEFAULT 12,
  ADD COLUMN w_md TINYINT NOT NULL DEFAULT 12,
  ADD COLUMN w_lg TINYINT NOT NULL DEFAULT 12,
  ADD COLUMN new_row BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN card_style ENUM('PLAIN','RAISED','OUTLINED','TINTED') NOT NULL DEFAULT 'PLAIN',
  ADD CONSTRAINT ck_section_widths CHECK (w_xs BETWEEN 1 AND 12 AND w_sm BETWEEN 1 AND 12
                                          AND w_md BETWEEN 1 AND 12 AND w_lg BETWEEN 1 AND 12);

ALTER TABLE page
  ADD COLUMN tab_style ENUM('STANDARD','PILLS','SIDE') NOT NULL DEFAULT 'STANDARD',
  -- The page shows its built-in layout and text instead of its sections (Requirement 14). Set by V6 and the seed.
  ADD COLUMN built_in_layout BOOLEAN NOT NULL DEFAULT FALSE;
