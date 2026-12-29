import { useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import Box from '@mui/material/Box';
import Skeleton from '@mui/material/Skeleton';
import { Navigate } from 'react-router-dom';
import PageContainer from '../components/PageContainer';
import PageTitle from '../components/PageTitle';
import { notFoundMeta, resolveMeta } from '../data/pageMeta';
import NotFoundPage from '../pages/NotFoundPage';
import { cmsEnabled, isNotFound } from './api/client';
import { getPage, peekPage } from './api/pages';
import type { CmsPage } from './api/pages';
import { usesBuiltInLayout } from './builtInLayout';
import { CmsPageProvider, useCmsMeta } from './CmsContext';
import CmsTabSections from './CmsTabSections';

type State = { status: 'loading' } | { status: 'ready'; page: CmsPage } | { status: 'missing' } | { status: 'fallback' };

/** The CMS is asked for this path: it is switched on and the page does not keep its built-in layout. */
function cmsOwns(path: string): boolean {
  return cmsEnabled() && !usesBuiltInLayout(path);
}

function initialState(path: string): State {
  if (!cmsOwns(path)) return { status: 'fallback' };
  const known = peekPage(path);
  return known ? { status: 'ready', page: known } : { status: 'loading' };
}

/** Fetches the page of a route. Anything that is not an answer from the CMS ends as `fallback`. */
function useCmsPageState(path: string): State {
  const [state, setState] = useState<State>(() => initialState(path));
  useEffect(() => {
    if (!cmsOwns(path)) {
      setState({ status: 'fallback' });
      return;
    }
    let cancelled = false;
    setState(initialState(path));
    getPage(path).then(
      (page) => {
        if (!cancelled) setState({ status: 'ready', page });
      },
      (error: unknown) => {
        if (!cancelled) setState(isNotFound(error) ? { status: 'missing' } : { status: 'fallback' });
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
 * The route element of a page that the CMS owns (Requirement 10.1).
 *
 * - Loading: a skeleton in the page layout.
 * - An answer: a main-app page without code-driven parts is shown from its Sections. Every other page keeps `fallback`
 *   (its own component): PageShell shows the Sections of a BioPhoton page, and pages with code-driven parts take their
 *   text through `CmsOr` and `CmsSections`.
 * - A GROUP: go to its first published child.
 * - 404: the Not Found page.
 * - No answer (switched off, timeout, network error, 5xx): `fallback`, so the site keeps working without the backend.
 * - A page in `builtInLayoutPaths`: `fallback` at once, without a request (until the Phase 2 layout editor).
 */
export default function CmsPageRoute({ path, fallback }: { path: string; fallback: ReactNode }) {
  const state = useCmsPageState(path);
  const meta = useCmsMeta();
  const page = state.status === 'ready' ? state.page : null;
  const setMeta = meta?.set;
  useEffect(() => {
    if (page && page.kind === 'CONTENT' && setMeta) setMeta(page.path, metaFor(page));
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