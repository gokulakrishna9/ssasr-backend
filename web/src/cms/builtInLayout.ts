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
  '/biophoton/about?tab=vision-and-mission',
  '/biophoton/about?tab=history',
  '/biophoton/about?tab=institutional-partners',
  '/biophoton/research?tab=research-projects',
  '/biophoton/research?tab=featured-research',
  '/biophoton/research?tab=future-directions',
  '/biophoton/technology?tab=upe',
  '/biophoton/technology?tab=imaging',
  '/biophoton/facilities?tab=upe-facility',
  '/biophoton/facilities?tab=imaging',
  '/biophoton/facilities?tab=molecular-biology',
  '/biophoton/translation?tab=technology-pipeline',
  '/biophoton/translation?tab=validation',
  '/biophoton/translation?tab=industry-opportunities',
  '/biophoton/collaborate?tab=academic',
  '/biophoton/collaborate?tab=technology',
  '/biophoton/fund-research?tab=funding-opportunities',
  '/biophoton/fund-research?tab=equipment',
  '/biophoton/fund-research?tab=sponsor-a-researcher',
  '/biophoton/fund-research?tab=csr',
  '/biophoton/fund-research?tab=philanthropy',
  '/biophoton/news-and-events?tab=news',
  '/biophoton/news-and-events?tab=events',
  '/biophoton/news-and-events?tab=announcements',
]);

/**
 * The key of a Tab in these lists: `<page path>?tab=<slug>`. The BioPhoton sub-pages became Tabs of their section
 * page (Requirement 17.5), so they are listed by Tab; the backend keeps their old paths as the Tabs' `legacy_path`.
 */
export function tabKey(path: string, slug: string): string {
  return `${path}?tab=${slug}`;
}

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
  '/biophoton/researchers?tab=research-scholars',
  '/biophoton/researchers?tab=directory',
]);

/** False when an edit to the Sections of this page does not show on the site yet (the admin editor says so). */
export function cmsTextShown(path: string): boolean {
  return !builtInLayoutPaths.has(path) && !interleavedPaths.has(path);
}
