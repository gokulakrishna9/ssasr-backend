import { afterEach, describe, expect, it } from 'vitest';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import LeftNav from './LeftNav';
import { navigationData } from '../data/navigation';
import { findSection } from '../utils/navSection';
import { theme } from '../theme/theme';
import type { NavItem } from '../data/types';

const originalMatchMedia = window.matchMedia;
afterEach(() => {
  cleanup();
  window.matchMedia = originalMatchMedia;
});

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

  it('lists the BioPhoton sections as Groups, with only the current Group expanded', () => {
    renderNav(biophoton, '/biophoton/about/history');
    const sections = biophoton.subItems ?? [];
    // Every section is listed, in order, as a Group link with an arrow button.
    const groupLinks = itemLinks().filter((a) => sections.some((s) => s.path === a.getAttribute('href')));
    expect(groupLinks.map((a) => a.textContent)).toEqual(sections.map((s) => s.label));
    for (const s of sections) {
      expect(within(nav()).getByRole('button', { name: new RegExp(`^(Expand|Collapse) ${s.label}$`) })).toBeInTheDocument();
    }
    const about = sections.find((s) => s.label === 'About') as NavItem;
    // The About Group is expanded and its pages are listed.
    expect(within(nav()).getByRole('button', { name: 'Collapse About' })).toHaveAttribute('aria-expanded', 'true');
    for (const page of about.subItems ?? []) {
      expect(within(nav()).getByRole('link', { name: page.label })).toHaveAttribute('href', page.path);
    }
    // Every other Group is collapsed and its pages are not in the DOM.
    const research = sections.find((s) => s.label === 'Research') as NavItem;
    expect(within(nav()).getByRole('button', { name: 'Expand Research' })).toHaveAttribute('aria-expanded', 'false');
    expect(within(nav()).queryByRole('link', { name: research.subItems![0].label })).toBeNull();
  });
});

describe('LeftNav current page', () => {
  it('marks the current page and its Group', () => {
    renderNav(biophoton, '/biophoton/about/history');
    const page = within(nav()).getByRole('link', { name: 'History' });
    expect(page).toHaveAttribute('aria-current', 'page');
    expect(page).toHaveClass('Mui-selected');
    const group = within(nav()).getAllByRole('link').find((a) => a.getAttribute('href') === '/biophoton/about');
    expect(group).toHaveAttribute('aria-current', 'true');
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

  it('expands the Group of a newly opened page and keeps a Group the user opened', async () => {
    const view = renderNav(biophoton, '/biophoton/about/history');
    await userEvent.click(within(nav()).getByRole('button', { name: 'Expand Research' }));
    view.rerender(
      <ThemeProvider theme={theme}>
        <MemoryRouter>
          <LeftNav section={biophoton} currentPath="/biophoton/technology/upe" stickyTop={88} />
        </MemoryRouter>
      </ThemeProvider>,
    );
    expect(within(nav()).getByRole('button', { name: 'Collapse Technology' })).toBeInTheDocument();
    expect(within(nav()).getByRole('button', { name: 'Collapse Research' })).toBeInTheDocument();
    expect(within(nav()).getByRole('button', { name: 'Collapse About' })).toBeInTheDocument();
  });
});

describe('LeftNav Groups', () => {
  it('expands and collapses a Group with the arrow button, by click and by keyboard', async () => {
    renderNav(biophoton, '/biophoton/about/history');
    const expand = within(nav()).getByRole('button', { name: 'Expand Facilities' });
    await userEvent.click(expand);
    const collapse = within(nav()).getByRole('button', { name: 'Collapse Facilities' });
    expect(collapse).toHaveAttribute('aria-expanded', 'true');
    expect(within(nav()).getByRole('link', { name: 'UPE Facility' })).toBeInTheDocument();
    collapse.focus();
    await userEvent.keyboard('{Enter}');
    await waitFor(() => expect(within(nav()).queryByRole('link', { name: 'UPE Facility' })).toBeNull());
    within(nav()).getByRole('button', { name: 'Expand Facilities' }).focus();
    await userEvent.keyboard(' ');
    expect(within(nav()).getByRole('link', { name: 'UPE Facility' })).toBeInTheDocument();
  });

  it('points each arrow button at the list it controls', async () => {
    renderNav(biophoton, '/biophoton/about/history');
    const button = within(nav()).getByRole('button', { name: 'Collapse About' });
    const list = document.getElementById(button.getAttribute('aria-controls') as string);
    expect(list).not.toBeNull();
    expect(within(list as HTMLElement).getByRole('link', { name: 'History' })).toBeInTheDocument();
  });

  it('opens a collapsed Group instantly under reduced motion', async () => {
    window.matchMedia = ((query: string) => ({
      matches: query.includes('prefers-reduced-motion'),
      media: query,
      addEventListener: () => {},
      removeEventListener: () => {},
      addListener: () => {},
      removeListener: () => {},
      dispatchEvent: () => false,
      onchange: null,
    })) as unknown as typeof window.matchMedia;
    renderNav(biophoton, '/biophoton/about/history');
    await userEvent.click(within(nav()).getByRole('button', { name: 'Collapse About' }));
    // With a 0ms timeout the Collapse unmounts at once.
    expect(within(nav()).queryByRole('link', { name: 'History' })).toBeNull();
  });
});

describe('LeftNav keyboard (content-gaps Req 15.1)', () => {
  /** Links and buttons of the panel in DOM order, as the handler sees them. */
  const focusables = () => Array.from(nav().querySelectorAll<HTMLElement>('a[href], button:not([disabled])'));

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

  it('expands with Right and collapses with Left, on the Group link or its arrow button', async () => {
    renderNav(biophoton, '/biophoton/about/history');
    const facilities = within(nav()).getByRole('link', { name: 'Facilities' });
    facilities.focus();
    await userEvent.keyboard('{ArrowRight}');
    expect(within(nav()).getByRole('link', { name: 'UPE Facility' })).toBeInTheDocument();
    expect(document.activeElement).toBe(facilities);
    within(nav()).getByRole('button', { name: 'Collapse Facilities' }).focus();
    await userEvent.keyboard('{ArrowLeft}');
    await waitFor(() => expect(within(nav()).queryByRole('link', { name: 'UPE Facility' })).toBeNull());
  });

  it('moves from a page inside a Group to the Group with Left', async () => {
    renderNav(biophoton, '/biophoton/about/history');
    within(nav()).getByRole('link', { name: 'History' }).focus();
    await userEvent.keyboard('{ArrowLeft}');
    expect(document.activeElement).toBe(within(nav()).getByRole('link', { name: 'About' }));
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
