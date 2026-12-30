import { afterEach, describe, expect, it } from 'vitest';
import { cleanup, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import LeftNav from './LeftNav';
import { navigationData } from '../data/navigation';
import { findSection } from '../utils/navSection';
import { theme } from '../theme/theme';
import type { NavItem } from '../data/types';

afterEach(cleanup);

const research = findSection(navigationData, '/current-research') as NavItem;
const biophoton = findSection(navigationData, '/biophoton') as NavItem;

function renderNav(section: NavItem, currentPath: string) {
  return render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>
        <LeftNav section={section} currentPath={currentPath} stickyTop={88} />
      </MemoryRouter>
    </ThemeProvider>,
  );
}

const nav = () => screen.getByRole('navigation', { name: 'Section navigation' });
/** Item links of the panel in order (the heading excluded). */
const itemLinks = () => within(nav()).getAllByRole('link').slice(1);

describe('LeftNav content', () => {
  it('is a nav landmark named "Section navigation"', () => {
    renderNav(research, '/research-team');
    expect(nav().tagName).toBe('NAV');
    expect(nav()).toHaveAttribute('data-left-nav');
  });

  it('shows the Section name as a heading link to the Section path', () => {
    renderNav(research, '/research-team');
    const heading = within(nav()).getAllByRole('link')[0];
    expect(heading).toHaveTextContent('Research');
    expect(heading).toHaveAttribute('href', '/current-research');
  });

  it('lists the Research items with the labels, order, and paths of the navigation data', () => {
    renderNav(research, '/research-team');
    expect(itemLinks().map((a) => [a.textContent, a.getAttribute('href')])).toEqual(
      (research.subItems ?? []).map((i) => [i.label, i.path]),
    );
  });

  // Updated in place for the layout spec (Requirements 16.5, 17.4): the left navigation is one flat list. The
  // BioPhoton sub-pages are Tabs of their section page, so there are no Groups and no expand buttons.
  it('lists the BioPhoton section pages as one flat list, without Groups', () => {
    renderNav(biophoton, '/biophoton/about');
    const sections = biophoton.subItems ?? [];
    expect(sections).toHaveLength(12);
    expect(itemLinks().map((a) => [a.textContent, a.getAttribute('href')])).toEqual(sections.map((s) => [s.label, s.path]));
    expect(within(nav()).queryAllByRole('button')).toEqual([]);
    expect(within(nav()).queryByRole('link', { name: 'History' })).toBeNull();
  });
});

describe('LeftNav current page', () => {
  it('marks the current section page', () => {
    renderNav(biophoton, '/biophoton/about');
    const page = within(nav()).getByRole('link', { name: 'About' });
    expect(page).toHaveAttribute('aria-current', 'page');
    expect(page).toHaveClass('Mui-selected');
  });

  it('marks the section page of a page below it, such as a researcher profile', () => {
    renderNav(biophoton, '/biophoton/researchers/some-researcher');
    const marked = itemLinks().filter((a) => a.hasAttribute('aria-current'));
    expect(marked.map((a) => [a.textContent, a.getAttribute('aria-current')])).toEqual([['Researchers', 'true']]);
    // "/biophoton/research" is a prefix of the text, not of the path, so Research stays unmarked.
    expect(within(nav()).getByRole('link', { name: 'Research' })).not.toHaveAttribute('aria-current');
  });

  it('marks every item that shares the current path, and the heading', () => {
    renderNav(research, '/current-research');
    const marked = within(nav()).getAllByRole('link').filter((a) => a.getAttribute('aria-current') === 'page');
    expect(marked.map((a) => a.textContent)).toEqual([
      'Research',
      'Study of Ultraweak Photon Emission from plant under abiotic stresses',
    ]);
  });

  it('marks nothing else as the current page', () => {
    renderNav(research, '/polyhouse');
    const marked = within(nav()).getAllByRole('link').filter((a) => a.hasAttribute('aria-current'));
    expect(marked.map((a) => a.textContent)).toEqual(['Polyhouse Construction']);
  });
});

describe('LeftNav keyboard (content-gaps Req 15.1, layout spec Requirement 16.5)', () => {
  /** Links of the panel in DOM order, as the handler sees them. */
  const focusables = () => Array.from(nav().querySelectorAll<HTMLElement>('a[href]'));

  it('moves focus with Up, Down, Home and End', async () => {
    renderNav(research, '/research-team');
    const all = focusables();
    all[0].focus();
    await userEvent.keyboard('{ArrowDown}');
    expect(document.activeElement).toBe(all[1]);
    await userEvent.keyboard('{ArrowDown}{ArrowUp}');
    expect(document.activeElement).toBe(all[1]);
    await userEvent.keyboard('{End}');
    expect(document.activeElement).toBe(all[all.length - 1]);
    await userEvent.keyboard('{ArrowDown}');
    expect(document.activeElement).toBe(all[all.length - 1]); // stays on the last entry
    await userEvent.keyboard('{Home}');
    expect(document.activeElement).toBe(all[0]);
  });

  it('does nothing on Left and Right, which opened and closed the Groups', async () => {
    renderNav(biophoton, '/biophoton/about');
    const facilities = within(nav()).getByRole('link', { name: 'Facilities' });
    facilities.focus();
    await userEvent.keyboard('{ArrowRight}{ArrowLeft}');
    expect(document.activeElement).toBe(facilities);
    expect(itemLinks()).toHaveLength(12);
  });

  it('keeps the normal Tab order', async () => {
    renderNav(research, '/research-team');
    const all = focusables();
    all[0].focus();
    await userEvent.tab();
    expect(document.activeElement).toBe(all[1]);
  });
});

describe('LeftNav panel', () => {
  it('is 240px wide, sticky below the header, and scrolls on its own', () => {
    renderNav(research, '/research-team');
    const style = getComputedStyle(nav());
    expect(style.width).toBe('240px');
    expect(style.position).toBe('sticky');
    expect(style.top).toBe('88px');
    expect(style.overflowY).toBe('auto');
    expect(style.maxHeight).toBe('calc(100vh - 88px)');
  });
});
