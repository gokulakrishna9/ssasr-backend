import { useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import Box from '@mui/material/Box';
import Skeleton from '@mui/material/Skeleton';
import { Navigate } from 'react-router-dom';
import PageContainer from '../components/PageContainer';
import PageTitle from '../components/PageTitle';
import { knownTabMeta, notFoundMeta, resolveMeta } from '../data/pageMeta';
import NotFoundPage from '../pages/NotFoundPage';
import { cmsEnabled, isNotFound } from './api/client';
import { getPage, peekPage } from './api/pages';
import type { CmsPage } from './api/pages';
import { interleavedPaths, tabKey, usesBuiltInLayout } from './builtInLayout';
import { CmsPageProvider, useCmsMeta } from './CmsContext';
import CmsTabSections from './CmsTabSections';

type State = { status: 'loading' } | { status: 'ready'; page: CmsPage } | { status: 'missing' } | { status: 'fallback' };

/**
 * Whether the page shows its built-in layout and text (layout spec, Requirement 14.2). The backend's answer decides;
 * without one (an older backend, or no answer yet) the website's own lists do.
 */
function builtIn(page: CmsPage | undefined, path: string): boolean {
  if (page && typeof page.builtInLayout === 'boolean') return page.kind === 'CONTENT' && page.builtInLayout;
  return usesBuiltInLayout(path) || interleavedPaths.has(path);
}

/** A fetched page as a state: its sections, or the built-in page when it keeps its built-in layout. */
function stateOf(page: CmsPage, path: string): State {
  return builtIn(page, path) ? { status: 'fallback' } : { status: 'ready', page };
}

function initialState(path: string): State {
  if (!cmsEnabled()) return { status: 'fallback' };
  const known = peekPage(path);
  if (known) return stateOf(known, path);
  // A page listed as built-in shows its built-in content at once while the answer comes, instead of a skeleton.
  return usesBuiltInLayout(path) ? { status: 'fallback' } : { status: 'loading' };
}

/** Fetches the page of a route. Anything that is not an answer from the CMS ends as `fallback`. */
function useCmsPageState(path: string): State {
  const [state, setState] = useState<State>(() => initialState(path));
  useEffect(() => {
    if (!cmsEnabled()) {
      setState({ status: 'fallback' });
      return;
    }
    let cancelled = false;
    setState(initialState(path));
    getPage(path).then(
      (page) => {
        if (!cancelled) setState(stateOf(page, path));
      },
      (error: unknown) => {
        if (!cancelled) setState(isNotFound(error) && !usesBuiltInLayout(path) ? { status: 'missing' } : { status: 'fallback' });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [path]);
  return state;
}
function CmsLoading() {
  return (
    <PageContainer sx={{ py: 3 }}>
      <div aria-busy="true" data-testid="cms-loading">
        <Skeleton variant="text" width="40%" height={48} />
        <Skeleton variant="rounded" height={160} sx={{ mt: 2 }} />
        <Skeleton variant="rounded" height={160} sx={{ mt: 2 }} />
      </div>
    </PageContainer>
  );
}

/** A main-app page made only of CMS text, in the layout of the built-in main pages. */
function CmsPageView({ page }: { page: CmsPage }) {
  return (
    <Box>
      {/* PageTitle has its own container; a second one around it would narrow the title bar */}
      <PageTitle title={page.title} breadcrumbs={[{ label: 'Home', path: '/' }, { label: page.title }]} />
      <PageContainer>
        <CmsTabSections page={page} />
      </PageContainer>
    </Box>
  );
}
function isBiophoton(path: string): boolean {
  return path === '/biophoton' || path.startsWith('/biophoton/');
}

/** Tab title and description for a page. The title keeps today's wording for the pages of the site. */
function metaFor(page: CmsPage) {
  const known = resolveMeta(page.path);
  const title = known === notFoundMeta ? `${page.title} | SSASR` : known.title;
  return { title, description: page.metaDescription && page.metaDescription.trim() !== '' ? page.metaDescription : known.description };
}

/**
 * The browser title of each Tab that was a sub-page (Requirement 17.8): today's wording for a Tab the website knows,
 * else `<page title of the Tab> | SSASR`. The description is the page's. Keyed `<path>?tab=<slug>`; the first Tab is
 * also the page's own address, because it is selected there.
 */
function tabMetas(page: CmsPage): [string, { title: string; description: string }][] {
  const description = metaFor(page).description;
  const entries: [string, { title: string; description: string }][] = [];
  page.tabs.forEach((tab, index) => {
    const pageTitle = tab.pageTitle?.trim();
    if (!pageTitle) return;
    const known = knownTabMeta(page.path, tab.slug);
    const value = { title: known ? known.title : `${pageTitle} | SSASR`, description };
    entries.push([tabKey(page.path, tab.slug), value]);
    if (index === 0) entries.push([page.path, value]);
  });
  return entries;
}

/**
 * The route element of a page that the CMS owns (Requirement 10.1).
 *
 * - Loading: a skeleton in the page layout.
 * - An answer: a main-app page without code-driven parts is shown from its Sections. Every other page keeps `fallback`
 *   (its own component): PageShell shows the Sections of a BioPhoton page, and pages with code-driven parts take their
 *   text through `CmsOr` and `CmsSections`.
 * - A GROUP: go to its first published child; a BioPhoton section page (`tabsPage`) shows its built-in Tabs.
 * - 404: the Not Found page.
 * - No answer (switched off, timeout, network error, 5xx): `fallback`, so the site keeps working without the backend.
 * - A page that keeps its built-in layout (the answer's `builtInLayout`; without an answer the lists in
 *   `builtInLayout.ts`): `fallback`. A listed page shows it at once, before the answer comes.
 */
export default function CmsPageRoute({ path, fallback, tabsPage = false }: { path: string; fallback: ReactNode; tabsPage?: boolean }) {
  const state = useCmsPageState(path);
  const meta = useCmsMeta();
  const page = state.status === 'ready' ? state.page : null;
  const setMeta = meta?.set;
  useEffect(() => {
    if (!page || page.kind !== 'CONTENT' || !setMeta) return;
    setMeta(page.path, metaFor(page));
    for (const [key, value] of tabMetas(page)) setMeta(key, value);
  }, [page, setMeta]);

  switch (state.status) {
    case 'loading':
      return <CmsLoading />;
    case 'missing':
      return <NotFoundPage />;
    case 'fallback':
      return <>{fallback}</>;
    case 'ready': {
      const { page: ready } = state;
      if (ready.kind === 'GROUP') {
        // A BioPhoton section that the backend has not converted yet: its children are Tabs on the website already.
        if (tabsPage) return <>{fallback}</>;
        return ready.redirectTo ? <Navigate to={ready.redirectTo} replace /> : <NotFoundPage />;
      }
      // BioPhoton pages are drawn by PageShell, which takes the CMS text from the context.
      if (ready.tabs.some((t) => t.hasCodeContent) || isBiophoton(ready.path)) {
        return <CmsPageProvider value={ready}>{fallback}</CmsPageProvider>;
      }
      return <CmsPageView page={ready} />;
    }
  }
}