import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ThemeProvider } from '@mui/material/styles';
import { MemoryRouter } from 'react-router-dom';
import { theme } from '../theme/theme';
import { navigationData } from '../data/navigation';
import { contactInfo } from '../data/contact';
import { relatedSites } from '../data/relatedSites';
import type { ChromePart, SiteChrome } from '../cms/api/siteChrome';
import { clearSiteChromeCache } from '../cms/api/siteChrome';
import useSiteChrome from '../cms/useSiteChrome';
import SiteFooter from './SiteFooter';
import { FooterChromeRow } from './SiteChromeParts';
import SiteHeader from './SiteHeader';

/** Layout spec, Requirements 15.2 to 15.5, 15.9, 15.11 and 18.6: the published header and footer on the website. */

const img = (id: number, alt: string) => ({ id, kind: 'IMAGE', src: `/api/v1/media/${id}`, alt });

const header: ChromePart = {
  logo: { image: img(7, 'SSASR emblem'), height: 'LARGE' },
  title: { text: 'Sri Sathya Sai Institute of Applied Spiritual Research' },
  extras: [
    { kind: 'TEXT', id: 't1', text: 'Since 1998', style: 'SUBTITLE' },
    { kind: 'IMAGE', id: 'i1', image: img(8, 'Partner badge'), height: 'SMALL', link: 'https://example.org/' },
    { kind: 'TEXT', id: 't2', text: 'Write to us', style: 'SMALL', link: '/contact' },
  ],
};

function showHeader(chrome: ChromePart | null | undefined, collapsed = false) {
  return render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>
        <SiteHeader navItems={navigationData} currentPath="/" chrome={chrome} collapsed={collapsed} />
      </MemoryRouter>
    </ThemeProvider>,
  );
}

function showFooter(chrome: ChromePart | null | undefined) {
  return render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>
        <SiteFooter contact={contactInfo} relatedSites={relatedSites} chrome={chrome} />
      </MemoryRouter>
    </ThemeProvider>,
  );
}

const homeLink = () => document.querySelector<HTMLAnchorElement>('[data-header-home]')!;

afterEach(() => cleanup());

describe('SiteHeader with a published header', () => {
  it('shows the built-in logo and no title without published content', () => {
    showHeader(null);
    expect(within(homeLink()).getByRole('img')).toHaveAttribute('src', '/assets/images/logo.png');
    expect(document.querySelector('[data-header-title]')).toBeNull();
    expect(document.querySelector('[data-header-extras]')).toBeNull();
  });

  it('shows the Logo and the Title in the link to the home page, and the Extra_Items before the menu', () => {
    showHeader(header);
    const home = homeLink();
    expect(home).toHaveAttribute('href', '/');
    expect(within(home).getByRole('img', { name: 'SSASR emblem' })).toHaveAttribute('src', '/api/v1/media/7');
    expect(within(home).getByText('Sri Sathya Sai Institute of Applied Spiritual Research')).toBeInTheDocument();

    const extras = document.querySelector<HTMLElement>('[data-header-extras]')!;
    const row = document.querySelector('[data-header-row]')!;
    const nav = within(row as HTMLElement).getByRole('navigation', { name: 'main navigation' });
    // before the menu, in document order
    expect(extras.compareDocumentPosition(nav) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect([...extras.querySelectorAll('[data-chrome-item]')].map((e) => e.getAttribute('data-chrome-item'))).toEqual(['TEXT', 'IMAGE', 'TEXT']);
    expect(within(extras).getByText('Since 1998').closest('a')).toBeNull();
    expect(within(extras).getByRole('img', { name: 'Partner badge' }).closest('a')).toHaveAttribute('href', 'https://example.org/');
    expect(within(extras).getByRole('link', { name: 'Write to us' })).toHaveAttribute('href', '/contact');
  });

  it('falls back to the built-in logo when only a Title is published', () => {
    showHeader({ title: { text: 'SSASR' }, extras: [] });
    expect(within(homeLink()).getByRole('img')).toHaveAttribute('src', '/assets/images/logo.png');
    expect(within(homeLink()).getByText('SSASR')).toBeInTheDocument();
  });

  it('keeps one row on phones and tablets: the Title is cut with an ellipsis, and the Extra_Items move into the menu drawer', async () => {
    showHeader(header, true);
    expect(document.querySelector('[data-header-extras]')).toBeNull();
    const title = document.querySelector<HTMLElement>('[data-header-title]')!;
    expect(getComputedStyle(title).textOverflow).toBe('ellipsis');
    expect(getComputedStyle(title).whiteSpace).toBe('nowrap');
    expect(getComputedStyle(within(homeLink()).getByRole('img')).height).toBe('32px');

    await userEvent.click(screen.getByRole('button', { name: 'open navigation menu' }));
    const drawerExtras = await waitFor(() => {
      const el = document.querySelector<HTMLElement>('[data-drawer-extras]');
      if (!el) throw new Error('drawer not open');
      return el;
    });
    // after the menu entries
    const drawerNav = screen.getAllByRole('navigation', { name: 'main navigation' }).at(-1)!;
    expect(drawerNav.compareDocumentPosition(drawerExtras) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(within(drawerExtras).getAllByRole('listitem')).toHaveLength(3);
    await userEvent.click(within(drawerExtras).getByRole('link', { name: 'Write to us' }));
    await waitFor(() => expect(document.querySelector('[data-drawer-extras]')).toBeNull());
  });

  it('uses the chosen Logo height from lg, and at most 48 px below it', () => {
    showHeader({ logo: { image: img(7, 'SSASR emblem'), height: 'LARGE' }, extras: [] });
    // jsdom applies no media queries, so the generated rules of the logo's class are read instead
    const logoClass = [...within(homeLink()).getByRole('img').classList].find((c) => c.startsWith('css-'))!;
    const css = [...document.querySelectorAll('style')].map((s) => s.textContent ?? '').join('').replace(/\s+/g, '');
    expect(css).toMatch(new RegExp(`@media\\(min-width:0px\\)\\{\\.${logoClass}\\{height:48px;?\\}`));
    expect(css).toMatch(new RegExp(`@media\\(min-width:${theme.breakpoints.values.lg}px\\)\\{\\.${logoClass}\\{height:64px;?\\}`));
  });
});

describe('SiteFooter with a published footer', () => {
  it('renders as before without published content', () => {
    showFooter({ extras: [] });
    expect(document.querySelector('[data-footer-chrome]')).toBeNull();
    expect(screen.getByRole('contentinfo')).toHaveTextContent('SSASR');
  });

  it('shows its Logo, Title and Extra_Items in one wrapping row above the columns', () => {
    showFooter({
      logo: { image: img(9, 'Footer emblem'), height: 'MEDIUM' },
      title: { text: 'SSASR, Prasanthi Nilayam' },
      extras: [
        { kind: 'TEXT', id: 'f1', text: 'Registered society', style: 'SMALL' },
        { kind: 'IMAGE', id: 'f2', image: img(10, 'Accreditation mark'), height: 'LARGE', link: '/about' },
      ],
    });
    const row = document.querySelector<HTMLElement>('[data-footer-chrome]')!;
    // desktop (jsdom matches no media query): one line, long texts end with an ellipsis (owner, D-1)
    expect(row).toHaveAttribute('data-one-line');
    expect(getComputedStyle(row).flexWrap).toBe('nowrap');
    expect(getComputedStyle(within(row).getByText('Registered society')).textOverflow).toBe('ellipsis');
    const home = within(row).getAllByRole('link')[0];
    expect(home).toHaveAttribute('href', '/');
    expect(within(home).getByRole('img', { name: 'Footer emblem' })).toHaveStyle({ height: '48px' });
    expect(within(home).getByText('SSASR, Prasanthi Nilayam')).toBeInTheDocument();
    expect(within(row).getByText('Registered society')).toBeInTheDocument();
    expect(within(row).getByRole('img', { name: 'Accreditation mark' })).toHaveStyle({ height: '48px' });
    expect(within(row).getByRole('img', { name: 'Accreditation mark' }).closest('a')).toHaveAttribute('href', '/about');
    // above today's columns
    const contact = screen.getByText(contactInfo.email, { exact: false });
    expect(row.compareDocumentPosition(contact) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });
});

describe('FooterChromeRow on phones and tablets', () => {
  it('wraps instead of cutting the texts', () => {
    render(
      <ThemeProvider theme={theme}>
        <MemoryRouter>
          <FooterChromeRow part={{ title: { text: 'SSASR' }, extras: [{ kind: 'TEXT', id: 'f1', text: 'Registered society', style: 'SMALL' }] }} collapsed />
        </MemoryRouter>
      </ThemeProvider>,
    );
    const row = document.querySelector<HTMLElement>('[data-footer-chrome]')!;
    expect(row).not.toHaveAttribute('data-one-line');
    expect(getComputedStyle(row).flexWrap).toBe('wrap');
    expect(getComputedStyle(within(row).getByText('Registered society')).whiteSpace).not.toBe('nowrap');
  });
});

describe('useSiteChrome', () => {
  const published: SiteChrome = { header, footer: { extras: [] } };

  function Probe() {
    const chrome = useSiteChrome();
    return <output data-testid="chrome">{chrome ? chrome.header.title?.text ?? '(no title)' : 'today'}</output>;
  }

  beforeEach(() => {
    clearSiteChromeCache();
    vi.stubEnv('VITE_CMS_ENABLED', 'true');
  });
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.unstubAllGlobals();
  });

  it('gives the published header and footer once per visit', async () => {
    const fetchMock = vi.fn(async (_url: string) => new Response(JSON.stringify(published), { status: 200, headers: { 'Content-Type': 'application/json' } }));
    vi.stubGlobal('fetch', fetchMock);
    render(<Probe />);
    expect(screen.getByTestId('chrome')).toHaveTextContent('today');
    await waitFor(() => expect(screen.getByTestId('chrome')).toHaveTextContent(header.title!.text));
    cleanup();
    render(<Probe />);
    expect(screen.getByTestId('chrome')).toHaveTextContent(header.title!.text);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(String(fetchMock.mock.calls[0][0])).toMatch(/\/site-chrome$/);
  });

  it('keeps today\'s header and footer while the backend does not answer, and asks again on the next visit', async () => {
    const fetchMock = vi.fn(async () => {
      throw new TypeError('offline');
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<Probe />);
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    expect(screen.getByTestId('chrome')).toHaveTextContent('today');
    cleanup();
    render(<Probe />);
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
  });

  it('asks nothing when the CMS is switched off', () => {
    vi.stubEnv('VITE_CMS_ENABLED', 'false');
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    render(<Probe />);
    expect(screen.getByTestId('chrome')).toHaveTextContent('today');
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
