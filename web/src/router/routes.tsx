import { Suspense, lazy, useCallback } from "react";
import Box from "@mui/material/Box";
import CircularProgress from "@mui/material/CircularProgress";
import { Navigate, Outlet, createBrowserRouter } from "react-router-dom";
import type { RouteObject } from "react-router-dom";
import DocumentMeta from "../components/DocumentMeta";
import PageLayout from "../components/PageLayout";
import ScrollToTop from "../components/ScrollToTop";
import { contactInfo } from "../data/contact";
import { resolveMeta } from "../data/pageMeta";
import CmsPageRoute from "../cms/CmsPageRoute";
import { CmsMetaProvider, useCmsMeta } from "../cms/CmsContext";
import useCmsNavigation from "../cms/useCmsNavigation";
import { relatedSites } from "../data/relatedSites";
import { societyInfo } from "../data/society";
import AboutPage from "../pages/AboutPage";
import BiophotonLabSetupPage from "../pages/BiophotonLabSetupPage";
import ContactPage from "../pages/ContactPage";
import CurrentResearchPage from "../pages/CurrentResearchPage";
import GalleryPage from "../pages/GalleryPage";
import HomePage from "../pages/HomePage";
import MembersPage from "../pages/MembersPage";
import NotFoundPage from "../pages/NotFoundPage";
import PlantElectrophysiologyPage from "../pages/PlantElectrophysiologyPage";
import PolyhousePage from "../pages/PolyhousePage";
import PublicationsPage from "../pages/PublicationsPage";
import ResearchProjectsPage from "../pages/ResearchProjectsPage";
import ResearchTeamPage from "../pages/ResearchTeamPage";
import { createBiophotonRoutes } from "./biophotonRoutes";
import { legacyRedirects, toRoutePath } from "./legacyRedirects";

/** Title and description: the CMS page's when it has been fetched, otherwise the built-in `resolveMeta` (Requirement 10.6). */
function MetaForRoute() {
  const cms = useCmsMeta();
  const resolve = useCallback(
    (path: string, tab: string | null) => (tab ? cms?.forPath(`${path}?tab=${tab}`) : undefined) ?? cms?.forPath(path) ?? resolveMeta(path, tab),
    [cms],
  );
  return <DocumentMeta resolve={resolve} />;
}

/** Root element: mounts ScrollToTop (Requirement 4.6) and DocumentMeta (content-gaps Req 11) once for every route. */
function RootLayout() {
  return (
    <CmsMetaProvider>
      <ScrollToTop />
      <MetaForRoute />
      <Outlet />
    </CmsMetaProvider>
  );
}

// The admin area is a separate chunk: visitors never download the editor (design "Frontend Design").
const AdminApp = lazy(() => import("../admin/AdminApp"));

function AdminRoute() {
  return (
    <Suspense
      fallback={
        <Box sx={{ display: "flex", justifyContent: "center", p: 8 }}>
          <CircularProgress aria-label="Loading" />
        </Box>
      }
    >
      <AdminApp />
    </Suspense>
  );
}

/** The page frame with the menu from the CMS (the built-in menu until it answers, and whenever it does not). */
function SiteLayout() {
  const navItems = useCmsNavigation();
  return <PageLayout navItems={navItems} contact={contactInfo} relatedSites={relatedSites} title={societyInfo.name} />;
}

// Legacy paths that are identical to a new route need no redirect (and would loop).
const legacyRedirectRoutes: RouteObject[] = legacyRedirects
  .filter(({ from, to }) => toRoutePath(from) !== toRoutePath(to))
  .map(({ from, to }) => ({
    path: toRoutePath(from),
    element: <Navigate to={to} replace />,
  }));

export const routes: RouteObject[] = [
  // Outside RootLayout and PageLayout: no public header, footer or page metadata (Requirement 9.1).
  { path: "/admin/*", element: <AdminRoute /> },
  {
    element: <RootLayout />,
    children: [
      {
        path: "/",
        element: <SiteLayout />,
        children: [
          { index: true, element: <CmsPageRoute path="/" fallback={<HomePage />} /> },
          { path: "about", element: <CmsPageRoute path="/about" fallback={<AboutPage />} /> },
          { path: "members", element: <CmsPageRoute path="/members" fallback={<MembersPage />} /> },
          { path: "research-projects", element: <CmsPageRoute path="/research-projects" fallback={<ResearchProjectsPage />} /> },
          { path: "research-team", element: <CmsPageRoute path="/research-team" fallback={<ResearchTeamPage />} /> },
          { path: "publications", element: <CmsPageRoute path="/publications" fallback={<PublicationsPage />} /> },
          { path: "current-research", element: <CmsPageRoute path="/current-research" fallback={<CurrentResearchPage />} /> },
          { path: "biophoton-lab-setup", element: <CmsPageRoute path="/biophoton-lab-setup" fallback={<BiophotonLabSetupPage />} /> },
          { path: "plant-electrophysiology", element: <CmsPageRoute path="/plant-electrophysiology" fallback={<PlantElectrophysiologyPage />} /> },
          { path: "polyhouse", element: <CmsPageRoute path="/polyhouse" fallback={<PolyhousePage />} /> },
          { path: "gallery", element: <CmsPageRoute path="/gallery" fallback={<GalleryPage />} /> },
          { path: "contact", element: <CmsPageRoute path="/contact" fallback={<ContactPage />} /> },
          ...createBiophotonRoutes(),
          ...legacyRedirectRoutes,
          { path: "*", element: <NotFoundPage /> },
        ],
      },
    ],
  },
];

/** Creates the browser router; `basename` comes from the single base-path config value. */
export function createAppRouter(basename?: string) {
  return createBrowserRouter(routes, { basename });
}
