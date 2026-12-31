import { afterEach, describe, expect, it, vi } from 'vitest';
import { useState } from 'react';
import { cleanup, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ThemeProvider } from '@mui/material/styles';
import { theme } from '../../theme/theme';
import { findComponent } from '../../cms/components/registry';
import type { StoredVideoConfig } from '../../cms/components/video/VideoRenderer';
import { media } from '../testing/fixtures';

/** Layout spec, Requirements 12.6 and 18.11: the editor of a video section. */

const picker = vi.hoisted(() => ({ kind: '' }));
vi.mock('../api/endpoints', () => ({
  getMedia: vi.fn(async (id: number) => media(id, { kind: 'VIDEO', contentType: 'video/mp4', title: id === 7 ? null : 'Lab tour', copyrightCleared: false })),
}));
vi.mock('../media/MediaPickerDialog', () => ({
  default: ({ open, onPick, kind }: { open: boolean; onPick: (m: { id: number }) => void; kind?: string }) => {
    picker.kind = kind ?? '';
    return open ? <button type="button" onClick={() => onPick({ id: 7 })}>Pick video 7</button> : null;
  },
}));

import VideoForm from './VideoForm';

let latest: StoredVideoConfig | null = null;
function Harness({ initial }: { initial: StoredVideoConfig }) {
  const [value, setValue] = useState(initial);
  latest = value;
  return <VideoForm idPrefix="v" value={value} onChange={setValue} />;
}

function show(initial: StoredVideoConfig) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <ThemeProvider theme={theme}>
      <QueryClientProvider client={client}>
        <Harness initial={initial} />
      </QueryClientProvider>
    </ThemeProvider>,
  );
}

afterEach(() => cleanup());

describe('VideoForm', () => {
  it('starts without a video, and cannot be saved until one is chosen', () => {
    const entry = findComponent('VIDEO')!;
    const fresh = entry.defaultConfig() as StoredVideoConfig;
    expect(fresh).toEqual({ video: null, autoplay: false, loop: false });
    expect(entry.ready(fresh)).toBe(false);
    expect(entry.ready({ ...fresh, video: 7 })).toBe(true);
    show(fresh);
    expect(screen.getByText('Choose a video of the media library.')).toBeInTheDocument();
  });

  it('picks a video from the library, which offers videos only, and warns what visitors will see', async () => {
    show({ video: null, autoplay: false, loop: false });
    await userEvent.click(screen.getByRole('button', { name: 'Choose a video' }));
    expect(picker.kind).toBe('VIDEO');
    await userEvent.click(screen.getByRole('button', { name: 'Pick video 7' }));
    expect(latest?.video).toBe(7);
    expect(await screen.findByText(/visitors see "Video missing" until an admin clears it/)).toBeInTheDocument();
    expect(screen.getByText(/No title: the page cannot be published/)).toBeInTheDocument();
  });

  it('sets autoplay without sound and loop', async () => {
    show({ video: 3, autoplay: false, loop: false });
    await userEvent.click(screen.getByRole('checkbox', { name: 'Start by itself, without sound' }));
    await userEvent.click(screen.getByRole('checkbox', { name: 'Play again at the end' }));
    expect(latest).toEqual({ video: 3, autoplay: true, loop: true });
  });

  it('turns a stored video id into a reference for the preview', () => {
    expect(findComponent('VIDEO')!.toPreview({ video: 3, autoplay: true, loop: false })).toEqual({
      video: { id: 3, kind: 'VIDEO', src: '/api/v1/media/3' },
      autoplay: true,
      loop: false,
    });
  });
});
