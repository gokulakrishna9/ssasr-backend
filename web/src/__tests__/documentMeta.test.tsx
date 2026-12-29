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
const biophotonPaths = [BIOPHOTON_BASE, ...navigationSections.flatMap((s) => s.items.map((i) => i.path))];
const profilePaths = researchers.map((r) => researcherPath(r.id));
const allPaths = [...mainPaths, ...biophotonPaths, ...profilePaths];

const duplicates = (values: string[]) => values.filter((v, i) => values.indexOf(v) !== i);
const meta = (attr: string, key: string) => document.head.querySelector(`meta[${attr}="${key}"]`)?.getAttribute('content');

describe('page metadata data', () => {
  it('lists every main and BioPhoton route', () => {
    for (const p of [...mainPaths, ...biophotonPaths]) expect(pageMeta[p], p).toBeDefined();
  });

  it('gives every route, including researcher profiles, a unique title and description (Req 11.2)', () => {
    const all = allPaths.map(resolveMeta);
    expect(all.every((m) => m !== notFoundMeta)).toBe(true);
    expect(duplicates(all.map((m) => m.title))).toEqual([]);
    expect(duplicates(all.map((m) => m.description))).toEqual([]);
  });

  it('formats titles as "<page> | SSASR", and uses the full name on the home page (Req 11.1)', () => {
    expect(resolveMeta('/').title).toBe('Sai Society for Advanced Scientific Research (SSASR)');
    for (const p of allPaths.filter((x) => x !== '/')) expect(resolveMeta(p).title).toMatch(/ \| SSASR$/);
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

    const target = `${BIOPHOTON_BASE}/research/future-directions`;
    await act(() => router.navigate(target));
    expect(document.title).toBe(pageMeta[target].title);
    expect(meta('name', 'description')).toBe(pageMeta[target].description);
    // One tag per name, not one per navigation.
    expect(document.head.querySelectorAll('meta[name="description"]')).toHaveLength(1);
  });
});
