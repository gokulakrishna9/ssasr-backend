// ssasr-left-nav Requirement 9.2: for every page route, the Section navigation is rendered exactly
// when the page belongs to a Section, and only items whose path is the route are marked current.
import { afterEach, describe, expect, it } from 'vitest';
import { cleanup, screen, within } from '@testing-library/react';
import fc from 'fast-check';
import { renderApp } from './helpers/router';
import { navigationData } from '../data/navigation';
import biophotonSections from '../data/biophoton/navigation';
import { findSection } from '../utils/navSection';

const mainPaths = [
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
  '/no-such-page',
];
// The former sub-pages are Tabs of their section page (layout spec, Requirement 17.5): each section page, and each of
// its Tabs by address.
const slugOf = (path: string) => path.slice(path.lastIndexOf('/') + 1);
const biophotonPaths = [
  '/biophoton',
  ...biophotonSections
    .filter((s) => s.items.length > 0)
    .flatMap((s) => [s.path, ...s.items.map((i) => `${s.path}?tab=${slugOf(i.path)}`)]),
];
const pagePaths = [...mainPaths, ...biophotonPaths];

afterEach(() => {
  cleanup();
  window.history.replaceState(null, '', '/');
});

describe('Left navigation over every route', () => {
  it('is rendered exactly on Section pages and marks only the current path', async () => {
    await fc.assert(
      fc.asyncProperty(fc.constantFrom(...pagePaths), async (path) => {
        cleanup();
        await renderApp(path, { direct: true });
        const pathname = path.split('?')[0];
        const nav = screen.queryByRole('navigation', { name: 'Section navigation' });
        const expected = findSection(navigationData, pathname);
        if (!expected) return nav === null;
        if (!nav) return false;
        const links = within(nav).getAllByRole('link');
        if (links[0].textContent !== expected.label) return false;
        // The list is flat (Requirement 17.4): every link is the heading or an entry, and none is nested.
        if (nav.querySelectorAll('ul ul').length > 0) return false;
        const marked = links.filter((a) => a.getAttribute('aria-current') === 'page');
        return marked.length > 0 && marked.every((a) => a.getAttribute('href') === pathname);
      }),
      { numRuns: 40 },
    );
  }, 120_000);

  it('covers both Sections and the pages without one', () => {
    const labels = new Set(pagePaths.map((p) => findSection(navigationData, p)?.label ?? 'none'));
    expect([...labels].sort()).toEqual(['BioPhoton', 'Research', 'none']);
  });
});
