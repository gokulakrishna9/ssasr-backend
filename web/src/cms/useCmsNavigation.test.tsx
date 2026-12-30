import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { navigationData } from '../data/navigation';
import { clearCmsCache } from './api/pages';
import type { CmsNavNode } from './api/pages';
import useCmsNavigation, { mapNavigation } from './useCmsNavigation';

const node = (path: string, label: string, kind: CmsNavNode['kind'] = 'CONTENT', children: CmsNavNode[] = [], linkTarget?: string): CmsNavNode => ({
  path, label, kind, children, ...(linkTarget ? { linkTarget } : {}),
});

const api: CmsNavNode[] = [
  node('/', 'Home'),
  node('/current-research', 'Research', 'CONTENT', [node('/research-projects', 'Research Projects'), node('/_link/9', 'Study of UPE', 'LINK', [], '/current-research')]),
  node('/biophoton', 'BioPhoton', 'CONTENT', [node('/biophoton/about', 'About', 'GROUP', [node('/biophoton/about/history', 'History')])]),
  node('/contact', 'Contact'),
];

describe('mapNavigation', () => {
  // Updated in place for the layout spec (Requirement 17.1): two levels; a third level from a backend that has not
  // converted its sub-pages to Tabs yet is left out.
  it('gives the shape SiteHeader and LeftNav use: a LINK goes to its target, only BioPhoton gets an activePrefix, two levels', () => {
    expect(mapNavigation(api)).toEqual([
      { label: 'Home', path: '/' },
      { label: 'Research', path: '/current-research', subItems: [{ label: 'Research Projects', path: '/research-projects' }, { label: 'Study of UPE', path: '/current-research' }] },
      { label: 'BioPhoton', path: '/biophoton', activePrefix: '/biophoton', subItems: [{ label: 'About', path: '/biophoton/about' }] },
      { label: 'Contact', path: '/contact' },
    ]);
  });

  it('an item without children has no subItems', () => {
    expect(mapNavigation([node('/a', 'A')])[0]).not.toHaveProperty('subItems');
  });
});

function Probe() {
  const items = useCmsNavigation();
  return <output data-testid="menu">{items.map((i) => i.label).join(',')}</output>;
}
const staticLabels = navigationData.map((i) => i.label).join(',');

beforeEach(() => {
  clearCmsCache();
  vi.stubEnv('VITE_CMS_ENABLED', 'true');
});
afterEach(() => {
  cleanup();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
});

describe('useCmsNavigation', () => {
  it('starts with the built-in menu and switches to the CMS menu when it answers', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(api), { status: 200 })));
    render(<Probe />);
    expect(screen.getByTestId('menu')).toHaveTextContent(staticLabels);
    await waitFor(() => expect(screen.getByTestId('menu')).toHaveTextContent('Home,Research,BioPhoton,Contact'));
  });

  it('keeps the built-in menu after an error, a timeout-like failure or an empty menu', async () => {
    for (const reply of [() => Promise.reject(new TypeError('x')), () => Promise.resolve(new Response('{}', { status: 500 })), () => Promise.resolve(new Response('[]', { status: 200 }))]) {
      clearCmsCache();
      vi.stubGlobal('fetch', vi.fn().mockImplementation(reply));
      const view = render(<Probe />);
      await new Promise((r) => setTimeout(r, 20));
      expect(screen.getByTestId('menu')).toHaveTextContent(staticLabels);
      view.unmount();
    }
  });

  it('is fetched once for the session', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(api), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);
    const first = render(<Probe />);
    await waitFor(() => expect(screen.getByTestId('menu')).toHaveTextContent('Home,Research,BioPhoton,Contact'));
    first.unmount();
    render(<Probe />);
    expect(screen.getByTestId('menu')).toHaveTextContent('Home,Research,BioPhoton,Contact'); // at once, from memory
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('makes no request when the CMS is switched off', () => {
    vi.stubEnv('VITE_CMS_ENABLED', 'false');
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    render(<Probe />);
    expect(screen.getByTestId('menu')).toHaveTextContent(staticLabels);
    expect(fetchMock).not.toHaveBeenCalled();
  });
});