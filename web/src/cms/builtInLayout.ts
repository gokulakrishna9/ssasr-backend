/**
 * Pages that keep their built-in layout and text until the Phase 2 layout editor exists (owner's decision, 2026-12-28).
 *
 * With the CMS, every Section is a full-width card in one column. These pages use grids and columns today, and drawn
 * from their Sections they are taller than their height budget at 1920x1080 (`npm run layout:check`). For these paths
 * CmsPageRoute shows the built-in page and does not ask the CMS. Their Sections exist in the CMS and can be edited, but
 * an edit does not show on the site until the path is removed from this list.
 *
 * Remove a path when the layout editor can give its Sections the built-in widths, then run the layout check with the
 * seeded backend.
 */
export const builtInLayoutPaths: ReadonlySet<string> = new Set([
  '/members',
  '/current-research',
  '/biophoton/about/vision-and-mission',
  '/biophoton/about/history',
  '/biophoton/about/institutional-partners',
  '/biophoton/research/research-projects',
  '/biophoton/research/featured-research',
  '/biophoton/research/future-directions',
  '/biophoton/technology/upe',
  '/biophoton/technology/imaging',
  '/biophoton/facilities/upe-facility',
  '/biophoton/facilities/imaging',
  '/biophoton/facilities/molecular-biology',
  '/biophoton/translation/technology-pipeline',
  '/biophoton/translation/validation',
  '/biophoton/translation/industry-opportunities',
  '/biophoton/collaborate/academic',
  '/biophoton/collaborate/technology',
  '/biophoton/fund-research/funding-opportunities',
  '/biophoton/fund-research/equipment',
  '/biophoton/fund-research/sponsor-a-researcher',
  '/biophoton/fund-research/csr',
  '/biophoton/fund-research/philanthropy',
  '/biophoton/news-and-events/news',
  '/biophoton/news-and-events/events',
  '/biophoton/news-and-events/announcements',
]);

export function usesBuiltInLayout(path: string): boolean {
  return builtInLayoutPaths.has(path);
}

/**
 * Pages whose text and code-driven parts alternate (the "interleaved" pages of the seed report). Their components
 * show the built-in text, because a Section can only go before or after the code-driven parts. Phase 2 again.
 */
export const interleavedPaths: ReadonlySet<string> = new Set([
  '/',
  '/biophoton',
  '/biophoton/researchers/research-scholars',
  '/biophoton/researchers/directory',
]);

/** False when an edit to the Sections of this page does not show on the site yet (the admin editor says so). */
export function cmsTextShown(path: string): boolean {
  return !builtInLayoutPaths.has(path) && !interleavedPaths.has(path);
}
