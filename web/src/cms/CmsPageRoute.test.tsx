import { act, cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ThemeProvider } from '@mui/material/styles';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { theme } from '../theme/theme';
import { clearCmsCache } from './api/pages';
import type { CmsPage, CmsSection as Section } from './api/pages';
import { REQUEST_TIMEOUT_MS } from './api/client';
import CmsOr from './CmsOr';
import CmsPageRoute from './CmsPageRoute';
import CmsSections from './CmsSections';
import PageShell from '../components/biophoton/PageShell';
import inventory from '../../scripts/layout-inventory.json';
import { builtInLayoutPaths } from './builtInLayout';
import { CmsMetaProvider, useCmsMeta } from './CmsContext';

const para = (t: string) => ({ type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text: t }] }] });
const section = (id: number, placement: 'TOP' | 'BOTTOM', heading: string | undefined, text: string): Section => ({ id, placement, heading, body: para(text) });
const page = (over: Partial<CmsPage> = {}): CmsPage => ({
  id: 1,
  path: '/about',
  kind: 'CONTENT',
  title: 'About SSASR',
  metaDescription: 'From the CMS',
  tabs: [{ slug: 'main', title: 'Main', hasCodeContent: false, sections: [section(1, 'TOP', 'Motivation', 'CMS text one'), section(2, 'TOP', undefined, 'CMS text two')] }],
  ...over,
});
const answer = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': status === 200 ? 'application/json' : 'application/problem+json' } });

function Where() {
  const l = useLocation();
  return <output data-testid="where">{l.pathname + l.search}</output>;
}
function MetaProbe({ path }: { path: string }) {
  const meta = useCmsMeta();
  const value = meta?.forPath(path);
  return <output data-testid="meta">{value ? `${value.title}|${value.description}` : 'none'}</output>;
}

function show(path = '/about', fallbackText = 'Built-in page', url = path) {
  return render(
    <ThemeProvider theme={theme}>
      <CmsMetaProvider>
        <MemoryRouter initialEntries={[url]}>
          <Where />
          <MetaProbe path={path} />
          <Routes>
            <Route path="/about" element={<CmsPageRoute path={path} fallback={<p>{fallbackText}</p>} />} />
            <Route path="/biophoton/about/history" element={<CmsPageRoute path={path} fallback={<p>{fallbackText}</p>} />} />
            <Route path="/code" element={<CmsPageRoute path={path} fallback={<div><p>{fallbackText}</p><CmsOr placement="TOP" fallback={<p>Built-in top</p>} /><CmsSections placement="BOTTOM" /></div>} />} />
            <Route path="*" element={<p>Somewhere else</p>} />
          </Routes>
        </MemoryRouter>
      </CmsMetaProvider>
    </ThemeProvider>,
  );
}

beforeEach(() => {
  clearCmsCache();
  vi.stubEnv('VITE_CMS_ENABLED', 'true');
});
afterEach(() => {
  cleanup();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

describe('CmsPageRoute', () => {
  it('asks for the page by path, shows a skeleton, then the Sections with their headings', async () => {
    let release: (r: Response) => void = () => {};
    const fetchMock = vi.fn().mockReturnValue(new Promise<Response>((resolve) => (release = resolve)));
    vi.stubGlobal('fetch', fetchMock);
    show();
    expect(screen.getByTestId('cms-loading')).toBeInTheDocument();
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/pages?path=%2Fabout');
    await act(async () => release(answer(page())));
    expect(await screen.findByRole('heading', { level: 1, name: 'About SSASR' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: 'Motivation' })).toBeInTheDocument();
    expect(screen.getByText('CMS text one')).toBeInTheDocument();
    expect(screen.getByText('CMS text two')).toBeInTheDocument();
    expect(screen.queryByText('Built-in page')).toBeNull();
    expect(screen.queryByTestId('cms-loading')).toBeNull();
    expect(screen.queryByRole('tablist')).toBeNull(); // one Tab: no Tab bar
  });

  it('puts the title and a Home breadcrumb of a main page in the title bar', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(page())));
    show('/about');
    expect(await screen.findByRole('heading', { level: 1, name: 'About SSASR' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Home' })).toHaveAttribute('href', '/');
  });
  it('shows a Tab bar only with more than one Tab and selects the Tab from ?tab=', async () => {
    const two = page({
      tabs: [
        { slug: 'main', title: 'Main', hasCodeContent: false, sections: [section(1, 'TOP', 'One', 'first tab text')] },
        { slug: 'details', title: 'Details', hasCodeContent: false, sections: [section(2, 'TOP', 'Two', 'second tab text')] },
      ],
    });
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(two)));
    show('/about', 'Built-in page', '/about?tab=details');
    expect(await screen.findByRole('tablist')).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Details' })).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByText('second tab text')).toBeInTheDocument();
    expect(screen.queryByText('first tab text')).toBeNull();

    await userEvent.click(screen.getByRole('tab', { name: 'Main' }));
    expect(screen.getByText('first tab text')).toBeInTheDocument();
    expect(screen.getByTestId('where')).toHaveTextContent('/about');
    expect(screen.getByTestId('where').textContent).not.toContain('tab=');

    await userEvent.click(screen.getByRole('tab', { name: 'Details' }));
    expect(screen.getByTestId('where')).toHaveTextContent('/about?tab=details');
  });

  it('an unknown ?tab= shows the first Tab', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(page())));
    show('/about', 'Built-in page', '/about?tab=nope');
    expect(await screen.findByText('CMS text one')).toBeInTheDocument();
  });

  it('a 404 shows the Not Found page, not the built-in page', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer({ status: 404, title: 'Not found', detail: 'Page not found.' }, 404)));
    show();
    expect(await screen.findByRole('heading', { name: 'Page Not Found' })).toBeInTheDocument();
    expect(screen.queryByText('Built-in page')).toBeNull();
  });

  it('a GROUP goes to the path it names, replacing the history entry', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer({ id: 2, path: '/about', kind: 'GROUP', title: 'About', redirectTo: '/biophoton/about/first', tabs: [] })));
    show();
    expect(await screen.findByText('Somewhere else')).toBeInTheDocument();
    expect(screen.getByTestId('where')).toHaveTextContent('/biophoton/about/first');
  });

  it('a GROUP without a target is Not Found', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer({ id: 2, path: '/about', kind: 'GROUP', title: 'About', tabs: [] })));
    show();
    expect(await screen.findByRole('heading', { name: 'Page Not Found' })).toBeInTheDocument();
  });

  it.each([
    ['a 500', () => Promise.resolve(answer({ status: 500, title: 'Server error' }, 500))],
    ['a 503', () => Promise.resolve(answer({ status: 503 }, 503))],
    ['a network error', () => Promise.reject(new TypeError('Failed to fetch'))],
    ['an answer that is not JSON', () => Promise.resolve(new Response('<html>', { status: 200 }))],
  ])('shows the built-in page after %s', async (_name, reply) => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(reply));
    show();
    expect(await screen.findByText('Built-in page')).toBeInTheDocument();
    expect(screen.queryByText('CMS text one')).toBeNull();
  });

  it('shows the built-in page when the CMS does not answer in five seconds', async () => {
    vi.useFakeTimers();
    vi.stubGlobal(
      'fetch',
      vi.fn().mockImplementation((_u: string, init: RequestInit) => new Promise((_, reject) => init.signal?.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError'))))),
    );
    show();
    expect(screen.getByTestId('cms-loading')).toBeInTheDocument();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(REQUEST_TIMEOUT_MS + 10);
    });
    expect(screen.getByText('Built-in page')).toBeInTheDocument();
  });

  it('shows the built-in page at once, with no request, when the CMS is switched off', () => {
    vi.stubEnv('VITE_CMS_ENABLED', 'false');
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    show();
    expect(screen.getByText('Built-in page')).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows a page it has fetched before without a skeleton, and asks once', async () => {
    const fetchMock = vi.fn().mockResolvedValue(answer(page()));
    vi.stubGlobal('fetch', fetchMock);
    show();
    await screen.findByText('CMS text one');
    cleanup();
    show();
    expect(screen.getByText('CMS text one')).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('does not keep a failed answer', async () => {
    const fetchMock = vi.fn().mockRejectedValueOnce(new TypeError('x')).mockResolvedValue(answer(page()));
    vi.stubGlobal('fetch', fetchMock);
    show();
    await screen.findByText('Built-in page');
    cleanup();
    show();
    expect(await screen.findByText('CMS text one')).toBeInTheDocument();
  });

  it('gives the document title and description of the page, keeping the title the site has for it', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(page())));
    show('/about');
    await screen.findByText('CMS text one');
    await waitFor(() => expect(screen.getByTestId('meta')).toHaveTextContent('About SSASR | SSASR|From the CMS'));
  });

  it('uses the page title for a path the site has no title for, and the built-in description without one', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(page({ path: '/brand-new', title: 'Brand New', metaDescription: undefined }))));
    show('/brand-new', 'x', '/about');
    await screen.findByText('CMS text one');
    await waitFor(() => expect(screen.getByTestId('meta').textContent).toMatch(/^Brand New \| SSASR\|/));
  });
});

describe('pages with code-driven parts', () => {
  const withCode = page({
    tabs: [
      {
        slug: 'main',
        title: 'Main',
        hasCodeContent: true,
        sections: [section(1, 'TOP', 'Top heading', 'CMS top text'), section(2, 'BOTTOM', undefined, 'CMS bottom text')],
      },
    ],
  });

  it('keeps the page component, which takes its text from the CMS through CmsOr and CmsSections', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(withCode)));
    show('/code', 'Page component', '/code');
    expect(await screen.findByText('Page component')).toBeInTheDocument();
    expect(screen.getByText('CMS top text')).toBeInTheDocument();
    expect(screen.getByText('CMS bottom text')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: 'Top heading' })).toBeInTheDocument();
    expect(screen.queryByText('Built-in top')).toBeNull();
  });

  it('CmsOr shows the built-in text and CmsSections nothing when there is no CMS answer', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('x')));
    show('/code', 'Page component', '/code');
    expect(await screen.findByText('Page component')).toBeInTheDocument();
    expect(screen.getByText('Built-in top')).toBeInTheDocument();
    expect(screen.queryByText('CMS bottom text')).toBeNull();
  });

  it('CmsOr shows nothing for a placement whose Sections an Editor removed', async () => {
    const noTop = page({ tabs: [{ slug: 'main', title: 'Main', hasCodeContent: true, sections: [section(2, 'BOTTOM', undefined, 'CMS bottom text')] }] });
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(noTop)));
    show('/code', 'Page component', '/code');
    expect(await screen.findByText('CMS bottom text')).toBeInTheDocument();
    expect(screen.queryByText('Built-in top')).toBeNull();
  });

  it('CmsOr and CmsSections outside CmsPageRoute use the built-in text', () => {
    render(
      <ThemeProvider theme={theme}>
        <MemoryRouter>
          <CmsOr placement="TOP" fallback={<p>Built-in top</p>} />
          <CmsSections placement="BOTTOM" />
        </MemoryRouter>
      </ThemeProvider>,
    );
    expect(screen.getByText('Built-in top')).toBeInTheDocument();
  });
});

describe('BioPhoton pages (PageShell)', () => {
  const shellRoute = (subtitle?: string) => (
    <PageShell title="Built-in title" subtitle={subtitle} breadcrumbs={[{ label: 'About', to: '/biophoton/about/about-ssasr' }, { label: 'History' }]}>
      <p>Built-in body</p>
    </PageShell>
  );
  function showShell(subtitle?: string) {
    return render(
      <ThemeProvider theme={theme}>
        <MemoryRouter initialEntries={['/biophoton/about/about-ssasr']}>
          <Routes>
            <Route path="/biophoton/about/about-ssasr" element={<CmsPageRoute path="/biophoton/about/about-ssasr" fallback={shellRoute(subtitle)} />} />
          </Routes>
        </MemoryRouter>
      </ThemeProvider>,
    );
  }
  const history = (sections: Section[], hasCodeContent = false) =>
    page({ path: '/biophoton/about/about-ssasr', title: 'History', tabs: [{ slug: 'main', title: 'Main', hasCodeContent, sections }] });

  it('shows the CMS title, the page breadcrumbs, the first Section as the subtitle and the rest as cards', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(history([section(1, 'TOP', undefined, 'Key milestones'), section(2, 'TOP', 'Founded', 'In 2014')]))));
    const { container } = showShell('Built-in subtitle');
    expect(await screen.findByRole('heading', { level: 1, name: 'History' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'About' })).toHaveAttribute('href', '/biophoton/about/about-ssasr');
    const subtitle = container.querySelector('[data-card-exempt="page subtitle"]');
    expect(subtitle?.textContent).toBe('Key milestones');
    expect(subtitle?.closest('[data-content-card]')).toBeNull();
    expect(screen.getAllByText('Key milestones')).toHaveLength(1); // not shown again as a card
    expect(screen.getByRole('heading', { level: 2, name: 'Founded' })).toBeInTheDocument();
    expect(screen.queryByText('Built-in body')).toBeNull();
    expect(screen.queryByText('Built-in subtitle')).toBeNull();
  });

  it('a page without a subtitle shows its first Section as a card', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(history([section(1, 'TOP', undefined, 'No books are listed yet.')]))));
    const { container } = showShell(undefined);
    expect(await screen.findByText('No books are listed yet.')).toBeInTheDocument();
    expect(container.querySelector('[data-card-exempt="page subtitle"]')).toBeNull();
    expect(screen.getByText('No books are listed yet.').closest('[data-content-card]')).not.toBeNull();
  });

  it('a first Section with a heading is not a subtitle', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(history([section(1, 'TOP', 'A heading', 'Body')]))));
    const { container } = showShell('Built-in subtitle');
    expect(await screen.findByRole('heading', { level: 2, name: 'A heading' })).toBeInTheDocument();
    expect(container.querySelector('[data-card-exempt="page subtitle"]')).toBeNull();
  });

  it('a page with code-driven parts keeps its body and takes only the subtitle from the CMS', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(history([section(1, 'TOP', undefined, 'CMS subtitle'), section(2, 'BOTTOM', undefined, 'After')], true))));
    showShell('Built-in subtitle');
    expect(await screen.findByText('Built-in body')).toBeInTheDocument();
    expect(screen.getByText('CMS subtitle')).toBeInTheDocument();
    expect(screen.queryByText('After')).toBeNull(); // the page component decides where BOTTOM goes
  });

  it('without a CMS answer it is the built-in page', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('x')));
    showShell('Built-in subtitle');
    expect(await screen.findByText('Built-in body')).toBeInTheDocument();
    expect(screen.getByText('Built-in subtitle')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'Built-in title' })).toBeInTheDocument();
  });

  it('CmsSections leaves out the Section that is shown as the subtitle', async () => {
    const withCode = history([section(1, 'TOP', undefined, 'CMS subtitle'), section(2, 'TOP', undefined, 'Top text')], true);
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(withCode)));
    render(
      <ThemeProvider theme={theme}>
        <MemoryRouter initialEntries={['/biophoton/about/about-ssasr']}>
          <Routes>
            <Route
              path="/biophoton/about/about-ssasr"
              element={<CmsPageRoute path="/biophoton/about/about-ssasr" fallback={<PageShell title="t" subtitle="s"><CmsOr placement="TOP" fallback={<p>x</p>} /></PageShell>} />}
            />
          </Routes>
        </MemoryRouter>
      </ThemeProvider>,
    );
    expect(await screen.findByText('Top text')).toBeInTheDocument();
    expect(screen.getAllByText('CMS subtitle')).toHaveLength(1);
  });
});

describe('pages that keep their built-in layout', () => {
  function showMembers() {
    return render(
      <ThemeProvider theme={theme}>
        <MemoryRouter initialEntries={['/members']}>
          <Routes>
            <Route path="/members" element={<CmsPageRoute path="/members" fallback={<p>Built-in members</p>} />} />
          </Routes>
        </MemoryRouter>
      </ThemeProvider>,
    );
  }
  const members = (builtInLayout: boolean | undefined) =>
    page({ path: '/members', title: 'Members', builtInLayout, tabs: [{ slug: 'main', title: 'Main', hasCodeContent: false, sections: [section(1, 'TOP', 'Patrons', 'CMS members text')] }] });

  // Layout spec, Requirement 14.2: the backend's setting decides; the website's list decides only without an answer.
  it('shows a listed page built-in at once, without a skeleton, while it asks the CMS', () => {
    const fetchMock = vi.fn().mockReturnValue(new Promise<Response>(() => {}));
    vi.stubGlobal('fetch', fetchMock);
    showMembers();
    expect(screen.getByText('Built-in members')).toBeInTheDocument();
    expect(screen.queryByTestId('cms-loading')).toBeNull();
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/pages?path=%2Fmembers');
  });

  it('keeps the built-in page when the CMS says the page keeps its built-in layout', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(members(true))));
    showMembers();
    await waitFor(() => expect(vi.mocked(fetch)).toHaveBeenCalled());
    await new Promise((r) => setTimeout(r, 20));
    expect(screen.getByText('Built-in members')).toBeInTheDocument();
    expect(screen.queryByText('CMS members text')).toBeNull();
  });

  it('shows the sections of a listed page once an admin has switched its built-in layout off', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(members(false))));
    showMembers();
    expect(await screen.findByText('CMS members text')).toBeInTheDocument();
    expect(screen.queryByText('Built-in members')).toBeNull();
  });

  it('shows the built-in page for a page the CMS marks built-in, even when the website does not list it', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(page({ builtInLayout: true }))));
    show('/about');
    await waitFor(() => expect(screen.getByText('Built-in page')).toBeInTheDocument());
    expect(screen.queryByText('CMS text one')).toBeNull();
  });

  it('falls back to the list when the backend does not say (an older backend) or does not answer', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer(members(undefined))));
    showMembers();
    await new Promise((r) => setTimeout(r, 20));
    expect(screen.getByText('Built-in members')).toBeInTheDocument();
    cleanup();
    clearCmsCache();
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer({ status: 404, title: 'Not found' }, 404)));
    showMembers();
    await new Promise((r) => setTimeout(r, 20));
    expect(screen.getByText('Built-in members')).toBeInTheDocument();
  });
  it('lists only page routes of the site', () => {
    const routes = Object.keys(inventory);
    for (const path of builtInLayoutPaths) expect(routes, path).toContain(path);
    expect(builtInLayoutPaths.size).toBe(26);
  });
});
