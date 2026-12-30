import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import LeftNavFrame, { LEFT_NAV_STORAGE_KEY, SectionNavDrawer } from './LeftNavFrame';
import { navigationData } from '../data/navigation';
import { findSection } from '../utils/navSection';
import { theme } from '../theme/theme';
import type { NavItem } from '../data/types';

/** Layout spec, Requirement 16 (collapsible left navigation) and 18.6. */

const biophoton = findSection(navigationData, '/biophoton') as NavItem;
const originalMatchMedia = window.matchMedia;

function reducedMotion(on: boolean) {
  window.matchMedia = ((query: string) => ({
    matches: on && query.includes('prefers-reduced-motion'),
    media: query,
    addEventListener: () => {},
    removeEventListener: () => {},
    addListener: () => {},
    removeListener: () => {},
    dispatchEvent: () => false,
    onchange: null,
  })) as unknown as typeof window.matchMedia;
}

function renderFrame() {
  return render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>
        <LeftNavFrame section={biophoton} currentPath="/biophoton/about" stickyTop={88} />
      </MemoryRouter>
    </ThemeProvider>,
  );
}

const nav = () => screen.queryByRole('navigation', { name: 'Section navigation' });
const hideButton = () => screen.getByRole('button', { name: 'Hide section navigation' });
const showButton = () => screen.getByRole('button', { name: 'Show section navigation' });
const frame = () => document.querySelector('[data-left-nav-frame]') as HTMLElement;

beforeEach(() => {
  window.localStorage.clear();
  reducedMotion(false);
});
afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  window.matchMedia = originalMatchMedia;
  window.localStorage.clear();
});

describe('LeftNavFrame on big screens', () => {
  it('starts open on a first visit, with a labelled hide button that controls the list (16.2, 16.3)', () => {
    renderFrame();
    expect(nav()).not.toBeNull();
    expect(hideButton()).toHaveAttribute('aria-expanded', 'true');
    const list = document.getElementById(hideButton().getAttribute('aria-controls') as string);
    expect(list).not.toBeNull();
    expect(within(list as HTMLElement).getAllByRole('link')).toHaveLength(12);
    expect(getComputedStyle(frame()).width).toBe('240px');
  });

  it('hides completely with a click: no width, list out of the DOM and the tab order, focus on the open button (16.1)', async () => {
    renderFrame();
    await userEvent.click(hideButton());
    expect(nav()).toBeNull();
    expect(screen.queryByRole('link', { name: 'About' })).toBeNull();
    expect(getComputedStyle(frame()).width).toBe('0px');
    expect(showButton()).toHaveAttribute('aria-expanded', 'false');
    expect(document.activeElement).toBe(showButton());
  });

  it('opens again with the button at the edge, and focus goes back to the hide button', async () => {
    renderFrame();
    await userEvent.click(hideButton());
    await userEvent.click(showButton());
    expect(nav()).not.toBeNull();
    expect(document.activeElement).toBe(hideButton());
    expect(screen.queryByRole('button', { name: 'Show section navigation' })).toBeNull();
  });

  it('works with the keyboard: Enter hides, Space opens (16.2)', async () => {
    renderFrame();
    hideButton().focus();
    await userEvent.keyboard('{Enter}');
    expect(nav()).toBeNull();
    expect(document.activeElement).toBe(showButton());
    await userEvent.keyboard(' ');
    expect(nav()).not.toBeNull();
  });

  it('remembers the choice in local storage and starts hidden on the next visit (16.3)', async () => {
    const first = renderFrame();
    await userEvent.click(hideButton());
    expect(window.localStorage.getItem(LEFT_NAV_STORAGE_KEY)).toBe('true');
    first.unmount();
    renderFrame();
    expect(nav()).toBeNull();
    await userEvent.click(showButton());
    expect(window.localStorage.getItem(LEFT_NAV_STORAGE_KEY)).toBe('false');
  });

  it('follows a change made in another tab of the site', () => {
    renderFrame();
    act(() => {
      window.localStorage.setItem(LEFT_NAV_STORAGE_KEY, 'true');
      window.dispatchEvent(new StorageEvent('storage', { key: LEFT_NAV_STORAGE_KEY, newValue: 'true' }));
    });
    expect(nav()).toBeNull();
  });

  it('keeps working when the browser refuses storage (private browsing)', async () => {
    vi.spyOn(window.localStorage, 'getItem').mockImplementation(() => {
      throw new DOMException('denied', 'SecurityError');
    });
    vi.spyOn(window.localStorage, 'setItem').mockImplementation(() => {
      throw new DOMException('denied', 'QuotaExceededError');
    });
    renderFrame();
    expect(nav()).not.toBeNull();
    await userEvent.click(hideButton());
    expect(nav()).toBeNull();
  });

  it('animates the width, and not under reduced motion (16.6)', () => {
    const view = renderFrame();
    expect(getComputedStyle(frame()).transition).toContain('width');
    view.unmount();
    reducedMotion(true);
    renderFrame();
    expect(getComputedStyle(frame()).transition).toBe('none');
  });
});

describe('SectionNavDrawer on small screens (16.4)', () => {
  function renderDrawer() {
    return render(
      <ThemeProvider theme={theme}>
        <MemoryRouter>
          <SectionNavDrawer section={biophoton} currentPath="/biophoton/about" />
        </MemoryRouter>
      </ThemeProvider>,
    );
  }
  const openButton = () => screen.getByRole('button', { name: 'Section navigation' });

  it('is closed by default and opens as a panel from the button', async () => {
    renderDrawer();
    expect(nav()).toBeNull();
    expect(openButton()).toHaveAttribute('aria-expanded', 'false');
    await userEvent.click(openButton());
    expect(nav()).not.toBeNull();
    expect(within(nav() as HTMLElement).getAllByRole('link')).toHaveLength(13); // the heading and 12 section pages
  });

  it('closes when the visitor picks a page', async () => {
    renderDrawer();
    await userEvent.click(openButton());
    await userEvent.click(within(nav() as HTMLElement).getByRole('link', { name: 'Research' }));
    await waitFor(() => expect(nav()).toBeNull());
  });

  it('closes with Escape and returns focus to the button', async () => {
    renderDrawer();
    await userEvent.click(openButton());
    await userEvent.keyboard('{Escape}');
    await waitFor(() => expect(nav()).toBeNull());
    await waitFor(() => expect(document.activeElement).toBe(openButton()));
  });

  it('closes when the visitor taps outside it', async () => {
    renderDrawer();
    await userEvent.click(openButton());
    const backdrop = document.querySelector('.MuiBackdrop-root') as HTMLElement;
    await userEvent.click(backdrop);
    await waitFor(() => expect(nav()).toBeNull());
  });
});
