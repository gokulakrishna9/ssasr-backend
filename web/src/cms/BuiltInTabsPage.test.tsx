import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ThemeProvider } from '@mui/material/styles';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { theme } from '../theme/theme';
import { clearCmsCache } from './api/pages';
import type { CmsPage, CmsTab } from './api/pages';
import BuiltInTabsPage from './BuiltInTabsPage';
import CmsPageRoute from './CmsPageRoute';
import { CmsMetaProvider, useCmsMeta } from './CmsContext';

/** Layout spec, Requirements 17.5, 17.6, 17.8, 17.10 and 17.11: a BioPhoton section page with its sub-pages as Tabs. */

const para = (t: string) => ({ type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text: t }] }] });
const tab = (over: Partial<CmsTab> & { slug: string; title: string }): CmsTab => ({
  hasCodeContent: false,
  pageTitle: null,
  builtInLayout: false,
  sections: [],
  ...over,
});
const converted = (tabs: CmsTab[]): CmsPage => ({
  id: 7,
  path: '/biophoton/about',
  kind: 'CONTENT',
  title: 'About',
  metaDescription: 'The About section, from the CMS',
  tabs,
});
const cmsTabs = [
  tab({ slug: 'about-ssasr', title: 'About SSASR', pageTitle: 'About SSASR', sections: [{ id: 1, placement: 'TOP', heading: 'From the CMS', body: para('CMS about text') }] }),
  tab({ slug: 'history', title: 'History', pageTitle: 'History', builtInLayout: true, sections: [{ id: 2, placement: 'TOP', heading: 'Edited', body: para('CMS history text') }] }),
  tab({ slug: 'extra', title: 'Extra', sections: [{ id: 3, placement: 'TOP', heading: 'Added', body: para('Editor text') }] }),
  tab({ slug: 'renamed', title: 'Renamed', pageTitle: 'A title the website does not know' }),
];
const answer = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

function Where() {
  const l = useLocation();
  return <output data-testid="where">{l.pathname + l.search}</output>;
}
function MetaProbe({ keys }: { keys: string[] }) {
  const meta = useCmsMeta();
  return <output data-testid="meta">{keys.map((k) => `${k}=${meta?.forPath(k)?.title ?? 'none'}`).join(';')}</output>;
}

function show(url = '/biophoton/about', metaKeys: string[] = []) {
  return render(
    <ThemeProvider theme={theme}>
      <CmsMetaProvider>
        <MemoryRouter initialEntries={[url]}>
          <Where />
          <MetaProbe keys={metaKeys} />
          <Routes>
            <Route path="/biophoton/about" element={<CmsPageRoute path="/biophoton/about" tabsPage fallback={<BuiltInTabsPage sectionPath="/biophoton/about" />} />} />
          </Routes>
        </MemoryRouter>
      </CmsMetaProvider>
    </ThemeProvider>,
  );
}

const tabLabels = () => screen.getAllByRole('tab').map((t) => t.textContent);
const heading = () => screen.getByRole('heading', { level: 1 }).textContent;

beforeEach(() => {
  clearCmsCache();
  vi.stubEnv('VITE_CMS_ENABLED', 'true');
});
afterEach(() => {
  cleanup();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
});

describe('BuiltInTabsPage while the backend does not answer (17.11)', () => {
  it('shows the sub-pages of the built-in data as Tabs, the first selected, each with its built-in page', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    show();
    await waitFor(() => expect(screen.getAllByRole('tab')).toHaveLength(6));
    expect(tabLabels()).toEqual(['About SSASR', 'Vision & Mission', 'History', 'Governance', 'Scientific Advisory', 'Institutional Partners']);
    expect(screen.getByRole('tab', { name: 'About SSASR' })).toHaveAttribute('aria-selected', 'true');
    expect(heading()).toBe('About SSASR');
  });

  it('selects a Tab by ?tab= and changes the address when another Tab is picked; the first Tab has no ?tab=', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    show('/biophoton/about?tab=history');
    await waitFor(() => expect(heading()).toBe('History'));
    expect(screen.getByText('Key milestones since 2014')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('tab', { name: 'Governance' }));
    expect(screen.getByTestId('where')).toHaveTextContent('/biophoton/about?tab=governance');
    await userEvent.click(screen.getByRole('tab', { name: 'About SSASR' }));
    expect(screen.getByTestId('where').textContent).toBe('/biophoton/about');
  });

  it('shows the first Tab for an unknown ?tab=', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    show('/biophoton/about?tab=no-such-tab');
    await waitFor(() => expect(heading()).toBe('About SSASR'));
  });

  it('draws the Tab bar under the title bar of the page', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    show();
    const bar = await screen.findByRole('tablist');
    const title = screen.getByRole('heading', { level: 1 });
    expect(title.compareDocumentPosition(bar) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });
});

describe('BuiltInTabsPage with the CMS answer', () => {
  it('lists the CMS Tabs in their order with their titles', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(converted(cmsTabs))));
    show();
    await waitFor(() => expect(tabLabels()).toEqual(['About SSASR', 'History', 'Extra', 'Renamed']));
  });

  it('shows a Tab from its Sections inside its built-in page frame, with the sub-page title', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(converted(cmsTabs))));
    show();
    expect(await screen.findByText('CMS about text')).toBeInTheDocument();
    expect(heading()).toBe('About SSASR');
  });

  it('shows the built-in page of a Tab that keeps its built-in layout, not its Sections (17.10)', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(converted(cmsTabs))));
    show('/biophoton/about?tab=history');
    expect(await screen.findByText('Key milestones since 2014')).toBeInTheDocument();
    expect(screen.queryByText('CMS history text')).toBeNull();
  });

  it('shows a Tab that an Editor added from its Sections, titled with the Tab title', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(converted(cmsTabs))));
    show('/biophoton/about?tab=extra');
    expect(await screen.findByText('Editor text')).toBeInTheDocument();
    expect(heading()).toBe('Extra');
    expect(within(screen.getByRole('tablist')).getByRole('tab', { name: 'Extra' })).toHaveAttribute('aria-selected', 'true');
  });

  it('gives each Tab that was a sub-page its browser title: known wording, else "<page title> | SSASR" (17.8)', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(converted(cmsTabs))));
    show('/biophoton/about', ['/biophoton/about', '/biophoton/about?tab=history', '/biophoton/about?tab=extra', '/biophoton/about?tab=renamed']);
    await waitFor(() =>
      expect(screen.getByTestId('meta').textContent).toBe(
        [
          '/biophoton/about=About SSASR – About | SSASR',
          '/biophoton/about?tab=history=History – About | SSASR',
          '/biophoton/about?tab=extra=none',
          '/biophoton/about?tab=renamed=A title the website does not know | SSASR',
        ].join(';'),
      ),
    );
  });

  it('shows the built-in Tabs when the backend still has the section as a menu group, instead of redirecting', async () => {
    const group: CmsPage = { id: 7, path: '/biophoton/about', kind: 'GROUP', title: 'About', redirectTo: '/biophoton/about/about-ssasr', tabs: [] };
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(group)));
    show();
    await waitFor(() => expect(screen.getAllByRole('tab')).toHaveLength(6));
    expect(screen.getByTestId('where').textContent).toBe('/biophoton/about');
  });
});
