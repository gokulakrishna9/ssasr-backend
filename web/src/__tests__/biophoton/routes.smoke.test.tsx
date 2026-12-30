import { format } from 'node:util';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, render } from '@testing-library/react';
import { RouterProvider, createMemoryRouter } from 'react-router-dom';
import type { RouteObject } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { routes } from '../../router/routes';
import { theme } from '../../theme/theme';
import navigationSections, { BIOPHOTON_BASE } from '../../data/biophoton/navigation';
import { researcherPath } from '../../data/biophoton/researcherDirectory';
import researchers from '../../data/biophoton/researchers';

// jsdom's AbortSignal is not accepted by Node's native Request, which the router builds on every
// client-side navigation (e.g. a redirect). Drop the signal so navigation works under jsdom.
const NativeRequest = globalThis.Request;
class JsdomSafeRequest extends NativeRequest {
  constructor(input: RequestInfo | URL, init?: RequestInit) {
    if (init && 'signal' in init) {
      const { signal: _signal, ...rest } = init;
      super(input, rest);
    } else {
      super(input, init);
    }
  }
}
globalThis.Request = JsdomSafeRequest as typeof Request;

// jsdom does not implement window.scrollTo, which ScrollToTop calls on every navigation.
beforeAll(() => {
  window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
});

// The section pages and each of their Tabs, the former sub-pages (layout spec, Requirement 17.5).
const slugOf = (path: string) => path.slice(path.lastIndexOf('/') + 1);
const sections = navigationSections.filter((s) => s.items.length > 0);
const tabPaths = sections.flatMap((s) => s.items.map((i) => `${s.path}?tab=${slugOf(i.path)}`));
const biophotonPaths = [BIOPHOTON_BASE, ...sections.map((s) => s.path), ...tabPaths];
const legacyPaths = [
  '/',
  '/about',
  '/members',
  '/research-projects',
  '/research-team',
  '/publications',
  '/current-research',
  '/biophoton-lab-setup',
  '/plant-electrophysiology',
  '/polyhouse',
  '/gallery',
  '/contact',
];

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  const result = render(
    <ThemeProvider theme={theme}>
      <RouterProvider router={router} />
    </ThemeProvider>,
  );
  return { router, ...result };
}

const notFound = (container: HTMLElement) => /page not found/i.test(container.textContent ?? '');

/** Collects every absolute path registered in a route tree. */
function collectPaths(list: RouteObject[], prefix = ''): string[] {
  return list.flatMap((r) => {
    const own = r.path ? `${prefix.replace(/\/$/, '')}/${r.path.replace(/^\//, '')}` : prefix;
    const children = r.children ? collectPaths(r.children, own) : [];
    return r.path && !r.index && !r.children ? [own, ...children] : children;
  });
}

describe('route table', () => {
  it('registers no path twice', () => {
    const paths = collectPaths(routes).filter((p) => p !== '/*' && !p.endsWith('/*'));
    const seen = new Set<string>();
    const duplicates = paths.filter((p) => (seen.has(p) ? true : (seen.add(p), false)));
    expect(duplicates).toEqual([]);
  });

  it('keeps the four overlapping paths on the main-app pages', () => {
    for (const p of ['/about', '/research-projects', '/publications', '/contact']) {
      const { router, container } = renderAt(p);
      expect(router.state.location.pathname).toBe(p);
      expect(container.querySelector('[href^="/biophoton"]')).not.toBeNull(); // shared header with BioPhoton menu
      expect(notFound(container)).toBe(false);
      cleanup();
    }
  });
});

describe('route smoke test: every page renders through the real router', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    cleanup();
  });

  it.each([...legacyPaths, ...biophotonPaths])('%s renders a heading without React errors or not-found', (p) => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    const { container } = renderAt(p);
    expect(errorSpy.mock.calls.map((c) => format(...c).split('\n')[0])).toEqual([]);
    expect(notFound(container)).toBe(false);
    expect(container.querySelector('h1, h2, h3, h4')).not.toBeNull();
    // content-gaps Req 11.4: exactly one h1 per page.
    expect(container.querySelectorAll('h1')).toHaveLength(1);
    for (const img of container.querySelectorAll('img')) {
      expect(img.getAttribute('alt') || '').not.toBe('');
    }
  });

  // Updated in place for the layout spec (Requirements 17.5, 17.6, 17.11): a section page is a page of its own and shows
  // its former sub-pages as Tabs, the first selected, from the built-in data while the backend does not answer.
  it('section pages stay at their address and show their sub-pages as Tabs, the first selected', () => {
    for (const section of sections) {
      const { router, container, unmount } = renderAt(section.path);
      expect(router.state.location.pathname).toBe(section.path);
      const tabs = [...container.querySelectorAll('[role="tab"]')];
      expect(tabs.map((t) => t.textContent), section.path).toEqual(section.items.map((i) => i.label));
      expect(tabs[0].getAttribute('aria-selected')).toBe('true');
      unmount();
    }
  });

  it('a Tab address selects that Tab', () => {
    const { container } = renderAt(`${BIOPHOTON_BASE}/about?tab=history`);
    const selected = container.querySelector('[role="tab"][aria-selected="true"]');
    expect(selected?.textContent).toBe('History');
    expect(container.querySelector('h1')?.textContent).toBe('History');
  });

  it('an unknown BioPhoton path renders the shared Not Found page', () => {
    const { container } = renderAt(`${BIOPHOTON_BASE}/no/such/page`);
    expect(notFound(container)).toBe(true);
  });

  it('marks the BioPhoton menu item as current on a BioPhoton route', () => {
    const { container } = renderAt(`${BIOPHOTON_BASE}/about?tab=history`);
    const current = container.querySelector(`nav a[href="${BIOPHOTON_BASE}"][aria-current]`);
    expect(current).not.toBeNull();
  });
});

describe('researcher profiles (content-gaps Req 5.2)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    cleanup();
  });

  it.each(researchers.map((r) => [r.id, r.name] as const))(
    'profile of %s renders its name as the page heading',
    (id, name) => {
      const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
      const { container } = renderAt(researcherPath(id));
      expect(errorSpy.mock.calls.map((c) => format(...c).split('\n')[0])).toEqual([]);
      expect(notFound(container)).toBe(false);
      expect(container.querySelector('h1')?.textContent).toBe(name);
    },
  );

  it('an unknown researcher id renders the shared Not Found page (design A1)', () => {
    const { container } = renderAt(researcherPath('no-such-person'));
    expect(notFound(container)).toBe(true);
  });

  it('no researcher id is shadowed by a Researchers sub-page path', () => {
    const section = navigationSections.find((s) => s.id === 'researchers');
    const subPages = new Set((section?.items ?? []).map((i) => i.path));
    expect(researchers.map((r) => researcherPath(r.id)).filter((p) => subPages.has(p))).toEqual([]);
  });
});