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
const biophotonPaths = ['/biophoton', ...biophotonSections.flatMap((s) => s.items.map((i) => i.path))];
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
        const nav = screen.queryByRole('navigation', { name: 'Section navigation' });
        const expected = findSection(navigationData, path);
        if (!expected) return nav === null;
        if (!nav) return false;
        const links = within(nav).getAllByRole('link');
        if (links[0].textContent !== expected.label) return false;
        const marked = links.filter((a) => a.getAttribute('aria-current') === 'page');
        return marked.length > 0 && marked.every((a) => a.getAttribute('href') === path);
      }),
      { numRuns: 40 },
    );
  }, 120_000);

  it('covers both Sections and the pages without one', () => {
    const labels = new Set(pagePaths.map((p) => findSection(navigationData, p)?.label ?? 'none'));
    expect([...labels].sort()).toEqual(['BioPhoton', 'Research', 'none']);
  });
});
