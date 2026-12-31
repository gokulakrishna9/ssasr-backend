import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefresh } from '../api/http';
import { resetSession } from '../api/session';
import { media } from '../testing/fixtures';
import { loginBody, mockApi, problem } from '../testing/mockApi';
import { renderAdmin } from '../testing/renderAdmin';
import { LAYOUT } from '../../layout/tokens';
import { fieldLabel, forSave, toPreview } from './model';
import type { ChromeContent, SiteChromeDraft } from './model';

/** Layout spec, Requirements 15.6, 15.7, 15.10 and 18.6: the "Header and footer" screen. */

vi.mock('../common/useAuthedImage', () => ({ default: () => null }));
vi.mock('../media/MediaPickerDialog', () => ({
  default: ({ open, onPick }: { open: boolean; onPick: (m: { id: number }) => void }) =>
    open ? (
      <div role="dialog" aria-label="Picker">
        <button type="button" onClick={() => onPick({ id: 7 })}>Pick image 7</button>
      </div>
    ) : null,
}));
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

const content: ChromeContent = {
  header: {
    logo: { image: 7, height: 'MEDIUM', visible: true },
    title: { text: 'SSASR', visible: true },
    extras: [
      { kind: 'TEXT', id: 't1', visible: true, text: 'Since 1998', style: 'SUBTITLE' },
      { kind: 'TEXT', id: 't2', visible: true, text: 'Write to us', style: 'SMALL', link: '/contact' },
    ],
  },
  footer: { extras: [] },
};

const draft = (over: Partial<SiteChromeDraft> = {}): SiteChromeDraft => ({
  version: 3, content, changed: false, updatedAt: '2030-01-01T00:00:00', publishedAt: '2030-01-01T00:00:00',
  publishedItemIds: ['header/t1', 'header/t2'], warnings: [], ...over,
});

const routes = (role: 'ADMIN' | 'EDITOR', d: SiteChromeDraft = draft()) => ({
  'POST /auth/refresh': { body: loginBody(role) },
  'GET /admin/site-chrome': { body: d },
  'GET /admin/media/7': { body: media(7) },
});

const header = () => screen.findByRole('region', { name: 'Header' });

describe('the Header and footer screen', () => {
  it('is in the admin menu and shows the draft of both parts', async () => {
    mockApi(routes('EDITOR'));
    renderAdmin('/admin/site-chrome');
    expect(await screen.findByRole('heading', { name: 'Header and footer' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Header and footer' })).toHaveAttribute('href', '/admin/site-chrome');
    const h = await header();
    expect(within(h).getByRole('textbox', { name: 'Header title' })).toHaveValue('SSASR');
    expect(within(h).getByRole('textbox', { name: 'Text of header item 1' })).toHaveValue('Since 1998');
    expect(within(h).getByText('More items (2 of 4)')).toBeInTheDocument();
    expect(within(screen.getByRole('region', { name: 'Footer' })).getByText('More items (0 of 6)')).toBeInTheDocument();
    expect(screen.getByText('Published')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Publish' })).toBeDisabled();
  });

  it('saves the whole draft with the version it read, items in their new order', async () => {
    const m = mockApi({ ...routes('EDITOR'), 'PUT /admin/site-chrome': (call) => ({ body: draft({ version: 4, content: (call.body as { content: ChromeContent }).content, changed: true }) }) });
    renderAdmin('/admin/site-chrome');
    const h = await header();
    const save = screen.getByRole('button', { name: 'Save' });
    expect(save).toBeDisabled();
    await userEvent.clear(within(h).getByRole('textbox', { name: 'Header title' }));
    await userEvent.type(within(h).getByRole('textbox', { name: 'Header title' }), '  SSASR Bengaluru ');
    await userEvent.click(within(h).getByRole('button', { name: 'Move header item 2 up' }));
    await userEvent.click(within(h).getByRole('button', { name: 'Add text' }));
    await userEvent.type(within(h).getByRole('textbox', { name: 'Text of header item 3' }), 'New label');
    expect(screen.getByText('Not saved')).toBeInTheDocument();
    await userEvent.click(save);
    await waitFor(() => expect(m.of('PUT', '/admin/site-chrome')).toHaveLength(1));
    const body = m.of('PUT', '/admin/site-chrome')[0].body as { version: number; content: ChromeContent };
    expect(body.version).toBe(3);
    expect(body.content.header.title).toEqual({ text: 'SSASR Bengaluru', visible: true });
    expect(body.content.header.extras.map((i) => (i.kind === 'TEXT' ? i.text : i.kind))).toEqual(['Write to us', 'Since 1998', 'New label']);
    expect(body.content.header.extras[2]).toMatchObject({ kind: 'TEXT', visible: true, style: 'SUBTITLE' });
    expect(body.content.header.extras[2].id).toMatch(/^[A-Za-z0-9_-]{1,40}$/);
    expect(await screen.findByText('Saved, not published')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Publish' })).toBeEnabled();
  });

  it('adds an image item from the media library and hides an item', async () => {
    const m = mockApi({ ...routes('EDITOR'), 'PUT /admin/site-chrome': (call) => ({ body: draft({ version: 4, content: (call.body as { content: ChromeContent }).content, changed: true }) }) });
    renderAdmin('/admin/site-chrome');
    const f = await screen.findByRole('region', { name: 'Footer' });
    await userEvent.click(within(f).getByRole('button', { name: 'Add image' }));
    await userEvent.click(screen.getByRole('button', { name: 'Pick image 7' }));
    expect(within(f).getByText('More items (1 of 6)')).toBeInTheDocument();
    const h = await header();
    await userEvent.click(within(h).getAllByRole('checkbox', { name: 'Show' })[0]);
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(m.of('PUT', '/admin/site-chrome')).toHaveLength(1));
    const body = m.of('PUT', '/admin/site-chrome')[0].body as { content: ChromeContent };
    expect(body.content.footer.extras[0]).toMatchObject({ kind: 'IMAGE', image: 7, height: 'MEDIUM', visible: true });
    expect(body.content.header.extras[0]).toMatchObject({ id: 't1', visible: false });
  });

  it('lets an editor delete only items added since the last publish; an admin may delete published ones', async () => {
    mockApi(routes('EDITOR'));
    renderAdmin('/admin/site-chrome');
    const h = await header();
    expect(within(h).getByRole('button', { name: 'Delete header item 1' })).toBeDisabled();
    await userEvent.click(within(h).getByRole('button', { name: 'Add text' }));
    await userEvent.click(within(h).getByRole('button', { name: 'Delete header item 3' }));
    expect(within(h).getByText('More items (2 of 4)')).toBeInTheDocument();
    cleanup();
    resetSession();
    resetRefresh();

    mockApi(routes('ADMIN'));
    renderAdmin('/admin/site-chrome');
    const h2 = await header();
    await userEvent.click(within(h2).getByRole('button', { name: 'Delete header item 1' }));
    expect(within(h2).getByText('More items (1 of 4)')).toBeInTheDocument();
  });

  it('stops at four header items', async () => {
    const full = { ...content, header: { ...content.header, extras: [...content.header.extras, { kind: 'TEXT' as const, id: 't3', visible: true, text: 'c', style: 'SMALL' as const }, { kind: 'TEXT' as const, id: 't4', visible: true, text: 'd', style: 'SMALL' as const }] } };
    mockApi(routes('EDITOR', draft({ content: full })));
    renderAdmin('/admin/site-chrome');
    const h = await header();
    expect(within(h).getByRole('button', { name: 'Add text' })).toBeDisabled();
    expect(within(h).getByRole('button', { name: 'Add image' })).toBeDisabled();
  });

  it('shows the fields the backend refused, and the conflict when someone else saved first', async () => {
    let reply = problem(400, 'Invalid', { errors: [{ field: 'content.header.extras[0].link', message: 'must be an https, http, mailto or tel address or a path' }] });
    mockApi({ ...routes('EDITOR'), 'PUT /admin/site-chrome': () => reply });
    renderAdmin('/admin/site-chrome');
    const h = await header();
    await userEvent.type(within(h).getAllByRole('textbox', { name: 'Link (optional)' })[0], 'javascript:x');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Header, item 1, link: must be an https/)).toBeInTheDocument();
    expect(within(h).getAllByText('must be an https, http, mailto or tel address or a path')[0]).toBeInTheDocument();

    reply = problem(409, 'Someone else changed this record. Reload it and apply your change again.');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Someone else changed the header and footer/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Reload' })).toBeInTheDocument();
  });

  it('says so when an editor tries to delete a published item through another route', async () => {
    mockApi({ ...routes('EDITOR', draft({ changed: true, publishedItemIds: [] })), 'PUT /admin/site-chrome': problem(403, 'Forbidden') });
    renderAdmin('/admin/site-chrome');
    const h = await header();
    await userEvent.click(within(h).getByRole('button', { name: 'Delete header item 1' }));
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Only an admin can delete a published item/)).toBeInTheDocument();
  });

  it('publishes after the claim terms are confirmed', async () => {
    const saved = draft({ changed: true, warnings: [{ term: 'patent', field: 'header.extras[0].text' }] });
    const m = mockApi({ ...routes('EDITOR', saved), 'POST /admin/site-chrome/publish': { body: draft({ version: 3, changed: false }) } });
    renderAdmin('/admin/site-chrome');
    await header();
    await userEvent.click(screen.getByRole('button', { name: 'Publish' }));
    const dialog = await screen.findByRole('dialog', { name: 'Publish the header and footer?' });
    expect(within(dialog).getByText('"patent" in Header, item 1, text')).toBeInTheDocument();
    const confirm = within(dialog).getByRole('button', { name: 'Publish' });
    expect(confirm).toBeDisabled();
    await userEvent.click(within(dialog).getByRole('checkbox', { name: /I have checked these terms/ }));
    await userEvent.click(confirm);
    await waitFor(() => expect(m.of('POST', '/admin/site-chrome/publish')).toHaveLength(1));
    expect(m.of('POST', '/admin/site-chrome/publish')[0].body).toEqual({ version: 3, acknowledgeClaims: true });
    expect(await screen.findByText(/Published. Visitors see the new header and footer/)).toBeInTheDocument();
  });

  it('names the images that stop the publish', async () => {
    mockApi({
      ...routes('EDITOR', draft({ changed: true })),
      'POST /admin/site-chrome/publish': problem(400, 'Invalid', { errors: [{ field: 'header.logo.image', message: 'Image 7 is not cleared for copyright' }] }),
    });
    renderAdmin('/admin/site-chrome');
    await header();
    await userEvent.click(screen.getByRole('button', { name: 'Publish' }));
    const dialog = await screen.findByRole('dialog', { name: 'Publish the header and footer?' });
    await userEvent.click(within(dialog).getByRole('button', { name: 'Publish' }));
    expect(await within(dialog).findByText('Header, logo, image: Image 7 is not cleared for copyright')).toBeInTheDocument();
  });

  it('previews the unsaved header at phone, tablet and desktop width', async () => {
    mockApi(routes('EDITOR'));
    renderAdmin('/admin/site-chrome');
    const h = await header();
    await userEvent.type(within(h).getByRole('textbox', { name: 'Header title' }), ' Trust');
    await userEvent.click(screen.getByRole('button', { name: 'Preview' }));
    const preview = await screen.findByRole('dialog', { name: /Preview of the header and footer/ });
    const frame = preview.querySelector<HTMLElement>('[data-preview-frame]')!;
    expect(frame).toHaveAttribute('data-preview-width', String(LAYOUT.stageWidth));
    expect(within(frame).getByText('SSASR Trust')).toBeInTheDocument();
    expect(frame.querySelector('[data-header-extras]')).not.toBeNull();
    await userEvent.click(within(preview).getByRole('button', { name: 'Phone, 375 pixels wide' }));
    expect(preview.querySelector('[data-preview-frame]')).toHaveAttribute('data-preview-width', '375');
    // on a phone the items move into the menu drawer
    expect(preview.querySelector('[data-header-extras]')).toBeNull();
    expect(within(preview).getByRole('button', { name: 'open navigation menu' })).toBeInTheDocument();
  });
});

describe('the model of the screen', () => {
  it('trims texts and leaves out an empty Title or link before saving', () => {
    const saved = forSave({
      header: { title: { text: '   ', visible: true }, extras: [{ kind: 'TEXT', id: 'a', visible: true, text: ' Hi ', style: 'TITLE', link: '  ' }] },
      footer: { title: { text: ' Foot ', visible: false }, extras: [{ kind: 'IMAGE', id: 'b', visible: true, image: 3, height: 'LARGE', link: ' /about ' }] },
    });
    expect(saved).toEqual({
      header: { extras: [{ kind: 'TEXT', id: 'a', visible: true, text: 'Hi', style: 'TITLE' }] },
      footer: { title: { text: 'Foot', visible: false }, extras: [{ kind: 'IMAGE', id: 'b', visible: true, image: 3, height: 'LARGE', link: '/about' }] },
    });
  });

  it('previews only what visitors would see', () => {
    const shown = toPreview({
      header: { logo: { image: 7, height: 'SMALL', visible: false }, title: { text: 'T', visible: true }, extras: [{ kind: 'TEXT', id: 'a', visible: false, text: 'x', style: 'TITLE' }, { kind: 'TEXT', id: 'b', visible: true, text: '  ', style: 'TITLE' }] },
      footer: { logo: { image: 8, height: 'LARGE', visible: true }, extras: [] },
    });
    expect(shown).toEqual({
      header: { title: { text: 'T' }, extras: [] },
      footer: { logo: { image: { id: 8, kind: 'IMAGE', src: '/api/v1/media/8' }, height: 'LARGE' }, extras: [] },
    });
  });

  it('names a field of an error answer in plain words', () => {
    expect(fieldLabel('content.header.extras[1].text')).toBe('Header, item 2, text');
    expect(fieldLabel('footer.logo.image')).toBe('Footer, logo, image');
    expect(fieldLabel('content.header.extras')).toBe('Header, items');
    expect(fieldLabel('acknowledgeClaims')).toBe('Claim terms');
  });
});
