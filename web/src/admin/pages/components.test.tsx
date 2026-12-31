import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefresh } from '../api/http';
import { resetSession } from '../api/session';
import { media, pageDetail, pageList, sectionView, tabView } from '../testing/fixtures';
import { loginBody, mockApi } from '../testing/mockApi';
import { renderAdmin } from '../testing/renderAdmin';
import { previewTabs } from './PagePreview';

/** Layout spec, Requirements 11.8, 11.9, 11.11 and 18.11: component sections in the page editor. */

vi.mock('../common/useAuthedImage', () => ({ default: () => null }));
vi.mock('../media/MediaPickerDialog', () => ({
  default: ({ open, onPick }: { open: boolean; onPick: (m: { id: number }) => void }) =>
    open ? (
      <div role="dialog" aria-label="Picker">
        <button type="button" onClick={() => onPick({ id: 7 })}>Pick image 7</button>
      </div>
    ) : null,
}));

// The page editor mounts TipTap; slow when the whole suite runs in parallel.
vi.setConfig({ testTimeout: 20_000 });

beforeEach(() => {
  resetSession();
  resetRefresh();
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

const carouselSection = sectionView(4, {
  kind: 'COMPONENT',
  heading: 'Pictures',
  body: null,
  component: { type: 'CAROUSEL', config: { preset: 'CARDS', autoplay: false, slides: [{ image: 7, caption: 'The lab' }] } },
});
const detail = pageDetail({ tabs: [tabView({ sections: [sectionView(1), carouselSection] })] });
const base = {
  'POST /auth/refresh': { body: loginBody('ADMIN') },
  'GET /admin/pages/5': { body: detail },
  'GET /admin/pages': { body: pageList([detail.page]) },
  'GET /admin/media/7': { body: media(7) },
};

describe('component sections in the page editor', () => {
  it('offers Text and every registered component type in "Add section"', async () => {
    mockApi(base);
    renderAdmin('/admin/pages/5');
    await userEvent.click(await screen.findByRole('button', { name: /^Add section/ }));
    const menu = await screen.findByRole('menu');
    expect(within(menu).getAllByRole('menuitem').map((i) => i.textContent)).toEqual(['Text', 'Carousel of images', 'Video', 'Table from Excel or CSV', 'PDF document', 'Import Word document']);
  });

  it('creates a carousel section from its form, with the configuration and no body', async () => {
    const created = sectionView(9, { kind: 'COMPONENT', heading: null, body: null, component: { type: 'CAROUSEL', config: { preset: 'GALLERY', autoplay: true, slides: [{ image: 7 }] } } });
    const m = mockApi({ ...base, 'POST /admin/tabs/50/sections': { status: 201, body: { section: created, warnings: [] } } });
    renderAdmin('/admin/pages/5');
    await userEvent.click(await screen.findByRole('button', { name: /^Add section/ }));
    await userEvent.click(await screen.findByRole('menuitem', { name: 'Carousel of images' }));
    const dialog = await screen.findByRole('dialog', { name: 'New section: Carousel of images' });
    const add = within(dialog).getByRole('button', { name: 'Add section' });
    expect(add).toBeDisabled();
    await userEvent.click(await within(dialog).findByRole('button', { name: 'Add an image' }));
    await userEvent.click(screen.getByRole('button', { name: 'Pick image 7' }));
    await waitFor(() => expect(add).toBeEnabled());
    await userEvent.click(add);
    await waitFor(() => expect(m.of('POST', '/admin/tabs/50/sections')).toHaveLength(1));
    const body = m.of('POST', '/admin/tabs/50/sections')[0].body as Record<string, unknown>;
    expect(body).not.toHaveProperty('body');
    expect(body.component).toEqual({ type: 'CAROUSEL', config: { preset: 'GALLERY', autoplay: true, slides: [{ image: 7 }] } });
  });

  it('edits a carousel section in its form and saves only the configuration', async () => {
    const m = mockApi({ ...base, 'PUT /admin/sections/4': { body: { section: { ...carouselSection, version: 3 }, warnings: [] } } });
    renderAdmin('/admin/pages/5');
    await screen.findByRole('button', { name: 'Move Pictures up' });
    await userEvent.click(document.getElementById('section-4-header')!);
    const details = await waitFor(() => {
      const el = document.getElementById('section-4-content');
      if (!el) throw new Error('not open');
      return el;
    });
    expect(within(details).queryByRole('textbox', { name: /^Text of section/ })).toBeNull();
    const caption = await within(details).findByRole('textbox', { name: 'Caption of slide 1' });
    await userEvent.clear(caption);
    await userEvent.type(caption, 'Inside the lab');
    await userEvent.click(within(details).getByRole('button', { name: 'Save section' }));
    await waitFor(() => expect(m.of('PUT', '/admin/sections/4')).toHaveLength(1));
    const body = m.of('PUT', '/admin/sections/4')[0].body as Record<string, unknown>;
    expect(body).not.toHaveProperty('body');
    expect(body.component).toEqual({ config: { preset: 'CARDS', autoplay: false, slides: [{ image: 7, caption: 'Inside the lab' }] } });
  });

  it('previews a carousel from the draft, with media ids turned into image references', () => {
    const drafts = new Map([[4, { heading: 'Pictures', body: { type: 'doc' as const }, component: { type: 'CAROUSEL', config: { preset: 'HERO', autoplay: false, slides: [{ image: 7 }] } }, visible: true, placement: 'TOP' as const, layout: carouselSection.layout }]]);
    const section = previewTabs(detail, drafts)[0].sections.find((s) => s.id === 4)!;
    expect(section.kind).toBe('COMPONENT');
    expect(section.body).toBeUndefined();
    expect(section.component).toEqual({ type: 'CAROUSEL', config: { preset: 'HERO', autoplay: false, slides: [{ image: { id: 7, kind: 'IMAGE', src: '/api/v1/media/7' } }] } });
  });
});
