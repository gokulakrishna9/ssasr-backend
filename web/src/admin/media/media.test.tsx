import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefresh } from '../api/http';
import { resetSession } from '../api/session';
import { clearImageCache } from '../common/useAuthedImage';
import { media } from '../testing/fixtures';
import { loginBody, mockApi, problem } from '../testing/mockApi';
import { renderAdmin } from '../testing/renderAdmin';

const list = (items: ReturnType<typeof media>[]) => ({ body: { items, page: 0, size: 24, totalElements: items.length } });

beforeEach(() => {
  resetSession();
  resetRefresh();
  clearImageCache();
  URL.createObjectURL = vi.fn(() => 'blob:image');
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('the Media screen', () => {
  it('shows each image with its clearance, loading the file with the access token', async () => {
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('EDITOR') },
      'GET /admin/media': list([media(1, { copyrightCleared: true }), media(2, { altText: null })]),
      'GET /admin/media/1/file': { body: {} },
      'GET /admin/media/2/file': { body: {} },
    });
    renderAdmin('/admin/media');
    const first = await screen.findByRole('button', { name: 'Open Alt 1' });
    expect(within(first).getByText('Cleared')).toBeInTheDocument();
    const second = screen.getByRole('button', { name: 'Open img-2.png' });
    expect(within(second).getByText('Not cleared')).toBeInTheDocument();
    expect(within(second).getByText('No alt text')).toBeInTheDocument();
    await waitFor(() => expect(m.of('GET', '/admin/media/1/file')).toHaveLength(1));
    expect(m.of('GET', '/admin/media/1/file')[0].auth).toBe('Bearer token-EDITOR');
  });

  it('an Editor describes an image but cannot clear or delete it', async () => {
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('EDITOR') },
      'GET /admin/media': list([media(2)]),
      'GET /admin/media/2/file': { body: {} },
      'PUT /admin/media/2': { body: media(2, { altText: 'A new alt', version: 1 }) },
    });
    renderAdmin('/admin/media');
    await userEvent.click(await screen.findByRole('button', { name: 'Open Alt 2' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).queryByRole('checkbox')).toBeNull();
    expect(within(dialog).queryByRole('button', { name: 'Delete' })).toBeNull();
    expect(within(dialog).getByText(/hidden from visitors until an admin clears it/)).toBeInTheDocument();
    const alt = within(dialog).getByLabelText('Alt text');
    await userEvent.clear(alt);
    await userEvent.type(alt, 'A new alt');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(m.of('PUT', '/admin/media/2')).toHaveLength(1));
    // Every field is sent, the video fields too: the server replaces them all (layout spec, Requirement 12.4).
    expect(m.of('PUT', '/admin/media/2')[0].body).toEqual({ version: 0, altText: 'A new alt', caption: '', credit: '', copyrightNote: '', title: '', description: '', posterMediaId: null });
  });

  it('an Admin clears an image with its version and sees a refused delete', async () => {
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('ADMIN') },
      'GET /admin/media': list([media(2)]),
      'GET /admin/media/2/file': { body: {} },
      'PUT /admin/media/2/copyright': { body: media(2, { copyrightCleared: true, version: 1 }) },
      'DELETE /admin/media/2': problem(409, 'The image is used in a section. Remove it there first.'),
    });
    renderAdmin('/admin/media');
    await userEvent.click(await screen.findByRole('button', { name: 'Open Alt 2' }));
    const dialog = await screen.findByRole('dialog');
    await userEvent.click(within(dialog).getByRole('checkbox'));
    expect(await within(dialog).findByText('Copyright cleared: visitors see this image')).toBeInTheDocument();
    expect(m.of('PUT', '/admin/media/2/copyright')[0].body).toEqual({ version: 0, cleared: true, note: '' });
    await userEvent.click(within(dialog).getByRole('button', { name: 'Delete' }));
    await userEvent.click(within(screen.getByRole('dialog', { name: 'Delete this image?' })).getByRole('button', { name: 'Delete' }));
    expect(await within(dialog).findByText('The image is used in a section. Remove it there first.')).toBeInTheDocument();
  });

  it('uploads a file, refuses one over 5 MB without sending it, and shows the reason the server gives', async () => {
    let n = 0;
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('EDITOR') },
      'GET /admin/media': list([]),
      'POST /admin/media': () => (++n === 1 ? { status: 201, body: media(5) } : problem(400, 'invalid', { errors: [{ field: 'file', message: 'The file is not a JPEG, PNG, GIF or WebP image.' }] })),
      'GET /admin/media/5/file': { body: {} },
    });
    renderAdmin('/admin/media');
    // The Media screen takes images, videos and PDF files (layout spec, Requirement 13.18).
    const input = (await screen.findByLabelText('Choose files')) as HTMLInputElement;
    const ok = new File([new Uint8Array(10)], 'ok.png', { type: 'image/png' });
    const big = new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'big.png', { type: 'image/png' });
    const fake = new File(['text'], 'fake.png', { type: 'image/png' });
    await userEvent.upload(input, [ok, big, fake]);
    expect(await screen.findByText('big.png: larger than 5 MB.')).toBeInTheDocument();
    expect(screen.getByText('fake.png: The file is not a JPEG, PNG, GIF or WebP image.')).toBeInTheDocument();
    expect(m.of('POST', '/admin/media')).toHaveLength(2);
    expect((m.of('POST', '/admin/media')[0].body as FormData).get('file')).toBeInstanceOf(File);
  });
});