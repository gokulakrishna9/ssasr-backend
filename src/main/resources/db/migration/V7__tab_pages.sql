-- Sub-pages become tabs of their parent (spec ssasr-single-image-and-layout, Requirement 17).
-- The rows are converted at start-up by NavigationFlattener, not here, so that a database seeded after this migration
-- is converted too.
ALTER TABLE page_tab
  ADD COLUMN page_title VARCHAR(200) NULL,          -- title of the sub-page this tab was made from (browser title)
  ADD COLUMN built_in_layout BOOLEAN NOT NULL DEFAULT FALSE,  -- the tab shows the sub-page's built-in layout
  ADD COLUMN legacy_path VARCHAR(200) NULL,         -- the sub-page's old address; the seed does not recreate it
  ADD UNIQUE KEY uk_tab_legacy_path (legacy_path);
