import { useParams } from "react-router-dom";
import type { RouteObject } from "react-router-dom";
import { BIOPHOTON_BASE } from "../data/biophoton/navigation";
import type { BiophotonSection } from "../data/biophoton/navigation";
import biophotonSections from "../data/biophoton/navigation";
import researchers from "../data/biophoton/researchers";
import BuiltInTabsPage from "../cms/BuiltInTabsPage";
import { findBiophotonPage } from "../cms/builtInTabs";
import CmsPageRoute from "../cms/CmsPageRoute";
import BiophotonHomePage from "../pages/biophoton/BiophotonHomePage";
import ResearcherProfile from "../pages/biophoton/ResearcherProfile";
import NotFoundPage from "../pages/NotFoundPage";

export { findBiophotonPage };

/** Strips the leading slash and the /biophoton prefix so the path is relative to the parent route. */
function toChildPath(path: string): string {
  return path.replace(new RegExp(`^${BIOPHOTON_BASE}/`), "");
}

/** Researcher profile route (content-gaps Req 5.2): unknown ids get the shared NotFoundPage (design A1). */
function ResearcherProfileRoute() {
  const { researcherId } = useParams();
  return researchers.some((r) => r.id === researcherId) ? <ResearcherProfile /> : <NotFoundPage />;
}

/**
 * Builds the route objects for the BioPhoton site: the home page and one route per section page, which shows its
 * former sub-pages as Tabs (Requirement 17.5). The old sub-page addresses redirect to the Tabs (`legacyRedirects`).
 */
export function createBiophotonRoutes(sections: BiophotonSection[] = biophotonSections): RouteObject[] {
  const routes: RouteObject[] = [{ path: "biophoton", element: <CmsPageRoute path={BIOPHOTON_BASE} fallback={<BiophotonHomePage />} /> }];

  for (const section of sections) {
    if (section.items.length === 0) continue;
    for (const item of section.items) {
      if (!findBiophotonPage(item.component)) {
        throw new Error(`BioPhoton navigation item "${item.id}" names a missing page component: ${item.component}`);
      }
    }
    routes.push({
      path: `biophoton/${toChildPath(section.path)}`,
      element: <CmsPageRoute path={section.path} tabsPage fallback={<BuiltInTabsPage sectionPath={section.path} />} />,
    });
  }
  // The old sub-page paths (for example researchers/scientists) are static redirects and rank above this segment.
  routes.push({ path: "biophoton/researchers/:researcherId", element: <ResearcherProfileRoute /> });
  return routes;
}
