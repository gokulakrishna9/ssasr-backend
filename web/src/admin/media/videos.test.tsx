import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefresh } from '../api/http';
import { resetSession } from '../api/session';
import { media } from '../testing/fixtures';
import { loginBody, mockApi } from '../testing/mockApi';
import { renderAdmin } from '../testing/renderAdmin';

/** Layout spec, Requirements 12.1, 12.4, 12.8 and 13.18: videos in the media library. */

const uploads = vi.hoisted(() => ({ file: vi.fn() }));
vi.mock('../api/endpoints', async (original) => ({
  ...(await original<typeof import('../api/endpoints')>()),
  uploadMediaFile: uploads.file,
}));

// The dialog tests type into several fields; slow when the whole suite runs in parallel.
vi.setConfig({ testTimeout: 20_000 });

beforeEach(() => {
  resetSession();
  resetRefresh();
  uploads.file.mockReset();
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

const list = (items: ReturnType<typeof media>[]) => ({ body: { items, page: 0, size: 24, totalElements: items.length } });
const video = (id: number, over: Partial<ReturnType<typeof media>> = {}) =>
  media(id, { kind: 'VIDEO', contentType: 'video/mp4', width: null, height: null, sizeBytes: 50 * 1024 * 1024, altText: null, title: null, originalName: `tour-${id}.mp4`, ...over });

describe('videos in the media library', () => {
  it('sends a video to the streaming upload and shows its progress', async () => {
    let finish: (m: unknown) => void = () => {};
    uploads.file.mockImplementation((_file: File, onProgress: (f: number) => void) => {
      onProgress(0.4);
      return new Promise((resolve) => (finish = resolve));
    });
    mockApi({ 'POST /auth/refresh': { body: loginBody('EDITOR') }, 'GET /admin/media': list([]), 'GET /admin/media/9': { body: video(9) } });
    renderAdmin('/admin/media');
    const input = (await screen.findByLabelText('Choose files')) as HTMLInputElement;
    await userEvent.upload(input, new File([new Uint8Array(100)], 'tour.mp4', { type: 'video/mp4' }));
    expect(await screen.findByText('Uploading tour.mp4: 40%')).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: 'Upload of tour.mp4' })).toHaveAttribute('aria-valuenow', '40');
    finish(video(9));
    await waitFor(() => expect(screen.queryByText(/Uploading tour.mp4/)).toBeNull());
    expect(uploads.file.mock.calls[0][0].name).toBe('tour.mp4');
  });

  it('shows the kind and the missing title on the card, without downloading the video', async () => {
    const m = mockApi({ 'POST /auth/refresh': { body: loginBody('EDITOR') }, 'GET /admin/media': list([video(3, { key: 'lab-tour' })]) });
    renderAdmin('/admin/media');
    const card = await screen.findByRole('button', { name: 'Open tour-3.mp4' });
    expect(within(card).getByText('Video')).toBeInTheDocument();
    expect(within(card).getByText('No title')).toBeInTheDocument();
    expect(within(card).getByText('Key: lab-tour')).toBeInTheDocument();
    expect(within(card).getByText('50.0 MB')).toBeInTheDocument();
    expect(m.calls.some((c) => c.path.startsWith('/admin/media/3/file'))).toBe(false);
  });

  it('filters the library by kind', async () => {
    const m = mockApi({ 'POST /auth/refresh': { body: loginBody('EDITOR') }, 'GET /admin/media': list([]) });
    renderAdmin('/admin/media');
    await userEvent.click(await screen.findByRole('combobox', { name: 'Kind' }));
    await userEvent.click(await screen.findByRole('option', { name: 'Videos' }));
    await waitFor(() => expect(m.calls.some((c) => c.path.startsWith('/admin/media?') && c.path.includes('kind=VIDEO'))).toBe(true));
  });

  it('an Admin gives a video a title, a description and a key', async () => {
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('ADMIN') },
      'GET /admin/media': list([video(3)]),
      'PUT /admin/media/3': { body: video(3, { title: 'Lab tour', version: 1 }) },
      'PUT /admin/media/3/key': { body: video(3, { key: 'lab-tour', version: 1 }) },
    });
    renderAdmin('/admin/media');
    await userEvent.click(await screen.findByRole('button', { name: 'Open tour-3.mp4' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).queryByLabelText('Alt text')).toBeNull();
    expect(within(dialog).getByRole('button', { name: 'Play here' })).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'Choose a poster' })).toBeInTheDocument();
    await userEvent.type(within(dialog).getByLabelText('Key'), 'lab-tour');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Set key' }));
    await waitFor(() => expect(m.of('PUT', '/admin/media/3/key')).toHaveLength(1));
    expect(m.of('PUT', '/admin/media/3/key')[0].body).toEqual({ version: 0, key: 'lab-tour' });
    await userEvent.type(within(dialog).getByLabelText('Title'), 'Lab tour');
    await userEvent.type(within(dialog).getByLabelText('Description'), 'A walk through the lab');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    // m.of matches by prefix, so the key call is left out by the exact path
    const saves = () => m.calls.filter((c) => c.method === 'PUT' && c.path === '/admin/media/3');
    await waitFor(() => expect(saves()).toHaveLength(1));
    expect(saves()[0].body).toMatchObject({ title: 'Lab tour', description: 'A walk through the lab', posterMediaId: null });
  });

  it('an Editor sees the key but cannot change it', async () => {
    mockApi({ 'POST /auth/refresh': { body: loginBody('EDITOR') }, 'GET /admin/media': list([video(3, { key: 'lab-tour' })]) });
    renderAdmin('/admin/media');
    await userEvent.click(await screen.findByRole('button', { name: 'Open tour-3.mp4' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('Key: lab-tour')).toBeInTheDocument();
    expect(within(dialog).queryByLabelText('Key')).toBeNull();
  });
});
