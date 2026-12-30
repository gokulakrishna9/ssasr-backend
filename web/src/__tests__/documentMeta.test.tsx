import { act, render } from '@testing-library/react';
import { RouterProvider, createMemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { beforeAll, describe, expect, it, vi } from 'vitest';
import navigationSections, { BIOPHOTON_BASE } from '../data/biophoton/navigation';
import { researcherPath } from '../data/biophoton/researcherDirectory';
import researchers from '../data/biophoton/researchers';
import { notFoundMeta, pageMeta, resolveMeta } from '../data/pageMeta';
import { routes } from '../router/routes';
import { theme } from '../theme/theme';
// Patches jsdom's Request so client-side navigation works (see the helper).
import './helpers/router';

/** Content-gaps Req 11.1 to 11.3: per-route title, description and Open Graph tags. */

beforeAll(() => {
  window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
});

const mainPaths = [
  '/', '/about', '/members', '/research-projects', '/research-team', '/publications', '/current-research',
  '/biophoton-lab-setup', '/plant-electrophysiology', '/polyhouse', '/gallery', '/contact',
];
/** The former sub-pages are Tabs of their section page (Requirement 17.5), keyed `<section path>?tab=<slug>`. */
const slugOf = (path: string) => path.slice(path.lastIndexOf('/') + 1);
const sections = navigationSections.filter((s) => s.items.length > 0);
const sectionPaths = sections.map((s) => s.path);
const tabKeys = sections.flatMap((s) => s.items.map((i) => `${s.path}?tab=${slugOf(i.path)}`));
const biophotonPaths = [BIOPHOTON_BASE, ...tabKeys];
const profilePaths = researchers.map((r) => researcherPath(r.id));
const allPaths = [...mainPaths, ...biophotonPaths, ...profilePaths];
/** resolveMeta for a key that may carry `?tab=`. */
const metaOf = (key: string) => {
  const [path, query] = key.split('?');
  return resolveMeta(path, query ? new URLSearchParams(query).get('tab') : null);
};

const duplicates = (values: string[]) => values.filter((v, i) => values.indexOf(v) !== i);
const meta = (attr: string, key: string) => document.head.querySelector(`meta[${attr}="${key}"]`)?.getAttribute('content');

describe('page metadata data', () => {
  it('lists every main and BioPhoton route', () => {
    for (const p of [...mainPaths, ...biophotonPaths, ...sectionPaths]) expect(pageMeta[p], p).toBeDefined();
  });

  it("gives a section page the title of its first Tab, and each Tab the section page's description (Req 17.8)", () => {
    for (const s of sections) {
      expect(metaOf(s.path), s.path).toEqual(metaOf(`${s.path}?tab=${slugOf(s.items[0].path)}`));
      for (const i of s.items) expect(metaOf(`${s.path}?tab=${slugOf(i.path)}`).description).toBe(metaOf(s.path).description);
    }
    expect(metaOf('/biophoton/about?tab=history').title).toBe('History – About | SSASR');
    expect(metaOf('/biophoton/about?tab=no-such-tab')).toBe(pageMeta['/biophoton/about']);
  });

  it('gives every route and Tab, including researcher profiles, a unique title, and every page a unique description (Req 11.2)', () => {
    const all = allPaths.map(metaOf);
    expect(all.every((m) => m !== notFoundMeta)).toBe(true);
    expect(duplicates(all.map((m) => m.title))).toEqual([]);
    const pages = [...mainPaths, BIOPHOTON_BASE, ...sectionPaths, ...profilePaths].map(metaOf);
    expect(duplicates(pages.map((m) => m.description))).toEqual([]);
  });

  it('formats titles as "<page> | SSASR", and uses the full name on the home page (Req 11.1)', () => {
    expect(resolveMeta('/').title).toBe('Sai Society for Advanced Scientific Research (SSASR)');
    for (const p of allPaths.filter((x) => x !== '/')) expect(metaOf(p).title).toMatch(/ \| SSASR$/);
  });

  it('falls back to the not-found metadata for unknown paths and unknown researchers', () => {
    expect(resolveMeta('/no/such/page')).toBe(notFoundMeta);
    expect(resolveMeta(researcherPath('no-such-person'))).toBe(notFoundMeta);
    expect(resolveMeta('/about/')).toBe(pageMeta['/about']);
  });
});

describe('DocumentMeta in the app', () => {
  it('sets the title, description and og tags, and updates them on navigation (Req 11.1, 11.3)', async () => {
    const router = createMemoryRouter(routes, { initialEntries: ['/about'] });
    render(
      <ThemeProvider theme={theme}>
        <RouterProvider router={router} />
      </ThemeProvider>,
    );
    expect(document.title).toBe(pageMeta['/about'].title);
    expect(meta('name', 'description')).toBe(pageMeta['/about'].description);
    expect(meta('property', 'og:title')).toBe(pageMeta['/about'].title);
    expect(meta('property', 'og:description')).toBe(pageMeta['/about'].description);
    expect(meta('property', 'og:url')).toBeTruthy();

    // An old sub-page address leads to its Tab, and the Tab's title is the browser title (Req 17.8, 17.9).
    const tab = `${BIOPHOTON_BASE}/research?tab=future-directions`;
    await act(() => router.navigate(`${BIOPHOTON_BASE}/research/future-directions`));
    expect(router.state.location.pathname + router.state.location.search).toBe(tab);
    expect(document.title).toBe(pageMeta[tab].title);
    expect(meta('name', 'description')).toBe(pageMeta[tab].description);
    const other = `${BIOPHOTON_BASE}/research?tab=featured-research`;
    await act(() => router.navigate(other));
    expect(document.title).toBe(pageMeta[other].title);
    // One tag per name, not one per navigation.
    expect(document.head.querySelectorAll('meta[name="description"]')).toHaveLength(1);
  });
});
