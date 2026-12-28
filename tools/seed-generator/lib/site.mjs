// The page and menu tree of ssasr-unified (design "Seed Generation", step 5). Pure functions on the data modules.

const STEP = 10;

/**
 * @param navigationData  the main menu (src/data/navigation.ts)
 * @param biophotonSections  the BioPhoton sections (src/data/biophoton/navigation.ts)
 * @param routes  every route of the app (scripts/layout-inventory.json)
 * @returns pages in an order where a parent comes before its children
 *
 * - A menu item whose path is a BioPhoton section root is a GROUP: it has no content and redirects to its first sub-page.
 * - A menu item whose path was already used by an earlier item (the Research item that repeats /current-research) is a LINK.
 * - Every other menu item is a CONTENT page. Routes that are not in the menu (the gallery) are CONTENT pages at the top level,
 *   not shown in the menu.
 */
export function buildPageTree({ navigationData, biophotonSections, routes }) {
  const groupPaths = new Set(biophotonSections.filter((s) => s.items.length > 0).map((s) => s.path));
  const pages = [];
  const seen = new Set();

  const add = (item, parentPath, index) => {
    const duplicate = seen.has(item.path);
    seen.add(item.path);
    const kind = duplicate ? "LINK" : groupPaths.has(item.path) ? "GROUP" : "CONTENT";
    pages.push({
      path: kind === "LINK" ? null : item.path, // a LINK has no address of its own; the importer gives it /_link/<id>
      kind,
      site: item.path.startsWith("/biophoton") ? "BIOPHOTON" : "MAIN",
      parentPath,
      menuLabel: item.label,
      sortOrder: (index + 1) * STEP,
      showInMenu: true,
      linkTarget: kind === "LINK" ? item.path : null,
    });
    if (!duplicate) (item.subItems ?? []).forEach((child, i) => add(child, item.path, i));
  };
  navigationData.forEach((item, i) => add(item, null, i));

  // routes that the menu does not list
  let extra = navigationData.length;
  for (const route of routes) {
    if (!seen.has(route)) {
      seen.add(route);
      pages.push({
        path: route,
        kind: "CONTENT",
        site: route.startsWith("/biophoton") ? "BIOPHOTON" : "MAIN",
        parentPath: null,
        menuLabel: null, // taken from the page title
        sortOrder: ++extra * STEP,
        showInMenu: false,
        linkTarget: null,
      });
    }
  }
  return pages;
}

/** Checks that the tree matches the routes. Returns a list of problems (empty when it is consistent). */
export function checkTree(pages, routes) {
  const problems = [];
  const contentPaths = new Set(pages.filter((p) => p.kind === "CONTENT").map((p) => p.path));
  for (const route of routes) if (!contentPaths.has(route)) problems.push(`route ${route} has no CONTENT page`);
  for (const path of contentPaths) if (!routes.includes(path)) problems.push(`CONTENT page ${path} is not a route`);
  const paths = new Set();
  for (const p of pages) {
    if (p.kind === "LINK") continue;
    if (paths.has(p.path)) problems.push(`path ${p.path} appears twice`);
    paths.add(p.path);
  }
  for (const p of pages) if (p.parentPath && !paths.has(p.parentPath)) problems.push(`${p.path} has an unknown parent ${p.parentPath}`);
  return problems;
}

export function countByKind(pages) {
  const counts = { CONTENT: 0, GROUP: 0, LINK: 0 };
  for (const p of pages) counts[p.kind] += 1;
  return counts;
}