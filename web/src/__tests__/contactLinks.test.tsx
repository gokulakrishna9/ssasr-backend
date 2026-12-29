import { cleanup, render } from '@testing-library/react';
import { RouterProvider, createMemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { routes } from '../router/routes';
import { theme } from '../theme/theme';
import './helpers/router';

/**
 * Content-gaps Req 15.2: every phone number and email address shown on the contact pages, the About
 * pages and in the footer (rendered on every route) is a tap-to-call or tap-to-email link.
 */

beforeAll(() => {
  window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
});
afterEach(cleanup);

const PHONE = /\+91[\d\s-]{8,}\d/g;
const EMAIL = /[\w.+-]+@[\w-]+\.[\w.]+/g;

const paths = [
  '/',
  '/about',
  '/contact',
  '/biophoton',
  '/biophoton/about/about-ssasr',
  '/biophoton/contact/general-contact',
  '/biophoton/contact/research-collaboration',
  '/biophoton/contact/funding-inquiry',
];

/** Phone numbers and email addresses in visible text that are not inside a matching link. */
function unlinked(root: HTMLElement): string[] {
  const problems: string[] = [];
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
  for (let node = walker.nextNode(); node; node = walker.nextNode()) {
    const text = node.textContent ?? '';
    const link = node.parentElement?.closest('a');
    const href = link?.getAttribute('href') ?? '';
    for (const m of text.match(PHONE) ?? []) {
      if (href.replace(/\s/g, '') !== `tel:${m.replace(/[\s-]/g, '')}`) problems.push(`phone ${m}`);
    }
    for (const m of text.match(EMAIL) ?? []) {
      // Email text inside a mailto: link is fine, also when the link pre-fills a subject.
      if (!href.toLowerCase().startsWith(`mailto:${m.toLowerCase()}`)) problems.push(`email ${m}`);
    }
  }
  return problems;
}

describe('contact links', () => {
  it.each(paths)('%s shows every phone number and email address as a link', (path) => {
    const router = createMemoryRouter(routes, { initialEntries: [path] });
    const { container } = render(
      <ThemeProvider theme={theme}>
        <RouterProvider router={router} />
      </ThemeProvider>,
    );
    expect(unlinked(container)).toEqual([]);
  });
});
