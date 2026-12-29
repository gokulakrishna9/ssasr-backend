// F-003: header labels and the Research menu (ssasr-fixes).
import { afterEach, describe, expect, it } from 'vitest';
import { cleanup, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import LeftNav from '../components/LeftNav';
import SiteHeader from '../components/SiteHeader';
import { navigationData } from '../data/navigation';
import type { NavItem } from '../data/types';
import { findSection } from '../utils/navSection';

afterEach(cleanup);

function renderHeader(currentPath: string) {
  return render(
    <MemoryRouter>
      <SiteHeader navItems={navigationData} currentPath={currentPath} title="SSASR" />
    </MemoryRouter>,
  );
}

function renderResearchNav() {
  const research = findSection(navigationData, '/current-research') as NavItem;
  return render(
    <MemoryRouter>
      <LeftNav section={research} currentPath="/" />
    </MemoryRouter>,
  );
}

/** Links of the top bar only. */
function topLevelLinks(container: HTMLElement): HTMLAnchorElement[] {
  const list = container.querySelector('nav[aria-label="main navigation"] > ul') as HTMLElement;
  return [...list.children].map((li) => li.querySelector(':scope > a') as HTMLAnchorElement);
}

describe('F-003 header labels', () => {
  it('shows the renamed top-level labels in order', () => {
    const { container } = renderHeader('/');
    expect(topLevelLinks(container).map((a) => a.textContent)).toEqual([
      'Home',
      'About',
      'Members/Patrons',
      'Research',
      'BioPhoton',
      'Contact',
    ]);
  });

  it('keeps every top-level link pointing where it did', () => {
    const { container } = renderHeader('/');
    expect(topLevelLinks(container).map((a) => a.getAttribute('href'))).toEqual([
      '/',
      '/about',
      '/members',
      '/current-research',
      '/biophoton',
      '/contact',
    ]);
  });

  // Updated in place by ssasr-left-nav: the Research sub-menu moved from the header dropdown to the
  // LeftNav, so the F-003 order and labels are asserted there.
  it('lists Research Projects, Research Team and Publications first under Research, then the existing items', () => {
    renderResearchNav();
    const nav = screen.getByRole('navigation', { name: 'Section navigation' });
    const entries = within(nav).getAllByRole('link').slice(1); // skip the "Research" heading
    expect(entries.map((a) => [a.textContent, a.getAttribute('href')])).toEqual([
      ['Research Projects', '/research-projects'],
      ['Research Team', '/research-team'],
      ['Publications', '/publications'],
      ['Biophoton Research and BPE Lab Setup', '/biophoton-lab-setup'],
      ['Plant Electrophysiological Experiments', '/plant-electrophysiology'],
      ['Polyhouse Construction', '/polyhouse'],
      ['Study of Ultraweak Photon Emission from plant under abiotic stresses', '/current-research'],
    ]);
  });

  it('no longer shows the old labels in the top bar or the Research menu', () => {
    // The BioPhoton dropdown keeps its own "About SSASR" sub-page entry; it is not part of F-003.
    const { container } = renderHeader('/');
    const links = topLevelLinks(container);
    renderResearchNav();
    const research = screen.getByRole('navigation', { name: 'Section navigation' });
    const text = links.map((a) => a.textContent).join('|') + '|' + (research.textContent ?? '');
    for (const old of ['About SSASR', 'Current Research', 'BioPhoton Research', 'Contact Us']) {
      expect(text).not.toContain(old);
    }
  });

  it.each(['/research-projects', '/research-team', '/publications', '/polyhouse', '/current-research'])(
    'highlights Research on %s',
    (path) => {
      const { container } = renderHeader(path);
      const research = topLevelLinks(container)[3];
      expect(research).toHaveAttribute('aria-current', path === '/current-research' ? 'page' : 'true');
      expect(getComputedStyle(research).fontWeight).toBe('700');
      // Exactly one top-level item is highlighted.
      expect(topLevelLinks(container).filter((a) => a.hasAttribute('aria-current'))).toHaveLength(1);
    },
  );

  // Updated in place by ssasr-left-nav: F-003 D6 (right-aligned dropdowns) no longer applies because the
  // desktop header has no dropdowns; this asserts that instead. layout:check still guards overflow.
  it('renders no dropdown under any top-level link on desktop', () => {
    const { container } = renderHeader('/');
    for (const a of topLevelLinks(container)) {
      expect((a.parentElement as HTMLElement).querySelector('ul'), `${a.textContent}`).toBeNull();
    }
  });

  it('F-004: lays the desktop logo and menu out on one row with unwrapped labels', () => {
    // jsdom does not lay out or apply media queries; this checks the base (smallest desktop) rules.
    // `npm run layout:check` proves the single row in Chrome at every desktop width.
    const { container } = renderHeader('/');
    const row = container.querySelector('[data-header-row]') as HTMLElement;
    expect(getComputedStyle(row).flexDirection).toBe('row');
    expect(getComputedStyle(row).alignItems).toBe('center');
    // The logo sizes (48 / 64 / 80px) are responsive media-query values, measured by layout:check.
    const nav = container.querySelector('nav[aria-label="main navigation"]') as HTMLElement;
    expect(getComputedStyle(nav).justifyContent).toBe('flex-end');
    for (const a of topLevelLinks(container)) {
      expect(getComputedStyle(a).whiteSpace).toBe('nowrap');
    }
  });

  it('still highlights BioPhoton on its sub-pages and nothing else in the top bar', () => {
    const { container } = renderHeader('/biophoton/about/history');
    const marked = topLevelLinks(container).filter((a) => a.hasAttribute('aria-current'));
    expect(marked.map((a) => a.textContent)).toEqual(['BioPhoton']);
  });
});
