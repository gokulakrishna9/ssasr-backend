import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { ThemeProvider } from '@mui/material/styles';
import { theme } from '../theme/theme';
import { clearMediaKeyCache } from '../cms/useMediaByKey';
import KeyedVideo from './KeyedVideo';
import VideoPlayer from './VideoPlayer';
import VideoRenderer from '../cms/components/video/VideoRenderer';

/** Layout spec, Requirements 12.6, 12.7, 12.9 and 18.11: videos on the website. */

const answer = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
const show = (node: React.ReactNode) => render(<ThemeProvider theme={theme}>{node}</ThemeProvider>);

beforeEach(() => clearMediaKeyCache());
afterEach(() => {
  cleanup();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
});

describe('VideoPlayer', () => {
  it('plays a video with its poster, and autoplay is always muted and inline', () => {
    const { container } = show(<VideoPlayer title="Tour" media={{ src: '/api/v1/media/7', title: 'Lab tour', poster: '/api/v1/media/8' }} autoplay loop />);
    const v = container.querySelector('video') as HTMLVideoElement;
    expect(v.getAttribute('src')).toBe('/api/v1/media/7');
    expect(v.getAttribute('poster')).toBe('/api/v1/media/8');
    expect(v.getAttribute('aria-label')).toBe('Lab tour');
    expect(v.muted).toBe(true);
    expect(v.autoplay).toBe(true);
    expect(v.loop).toBe(true);
    expect(v.hasAttribute('playsinline')).toBe(true);
  });

  it('holds the place of the player while the video is looked up', () => {
    const { container } = show(<VideoPlayer title="Tour" loading />);
    expect(screen.getByTestId('video-loading')).toBeInTheDocument();
    expect(container.querySelector('video')).toBeNull();
    expect(screen.queryByText('Video missing')).toBeNull();
  });
});

describe('KeyedVideo (Home and Gallery, Requirement 12.9)', () => {
  it('shows "Video missing" without a backend', () => {
    show(<KeyedVideo mediaKey="lab-tour" title="Lab Tour" />);
    expect(screen.getByRole('img', { name: 'Video missing: Lab Tour' })).toBeInTheDocument();
  });

  it('plays the cleared video with the key once the backend answers', async () => {
    vi.stubEnv('VITE_CMS_ENABLED', 'true');
    const fetchMock = vi.fn().mockResolvedValue(answer({ id: 7, kind: 'VIDEO', src: '/api/v1/media/7', title: 'Lab tour', poster: '/api/v1/media/8' }));
    vi.stubGlobal('fetch', fetchMock);
    const { container } = show(<KeyedVideo mediaKey="lab-tour" title="Lab Tour" />);
    expect(screen.getByTestId('video-loading')).toBeInTheDocument();
    await waitFor(() => expect(container.querySelector('video')).not.toBeNull());
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/media/key/lab-tour');
    expect(container.querySelector('video')?.getAttribute('poster')).toBe('/api/v1/media/8');
    expect(screen.getByRole('heading', { name: 'Lab Tour' })).toBeInTheDocument();
  });

  it('shows "Video missing" when no cleared video has the key', async () => {
    vi.stubEnv('VITE_CMS_ENABLED', 'true');
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(answer({ status: 404 }, 404)));
    show(<KeyedVideo mediaKey="lab-tour" title="Lab Tour" />);
    expect(await screen.findByRole('img', { name: 'Video missing: Lab Tour' })).toBeInTheDocument();
  });

  it('asks once per key in a visit', async () => {
    vi.stubEnv('VITE_CMS_ENABLED', 'true');
    const fetchMock = vi.fn().mockResolvedValue(answer({ id: 7, kind: 'VIDEO', src: '/api/v1/media/7' }));
    vi.stubGlobal('fetch', fetchMock);
    const { container } = show(
      <>
        <KeyedVideo mediaKey="lab-tour" title="One" />
        <KeyedVideo mediaKey="lab-tour" title="Two" />
      </>,
    );
    await waitFor(() => expect(container.querySelectorAll('video')).toHaveLength(2));
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});

describe('the VIDEO component (Requirements 12.6, 12.7)', () => {
  it('plays a cleared video without a heading of its own', () => {
    const { container } = show(<VideoRenderer config={{ video: { id: 7, kind: 'VIDEO', src: '/api/v1/media/7', title: 'Lab tour' }, autoplay: false, loop: true }} label="Our lab" />);
    expect(container.querySelector('video')?.getAttribute('src')).toBe('/api/v1/media/7');
    expect((container.querySelector('video') as HTMLVideoElement).loop).toBe(true);
    expect(screen.queryByRole('heading')).toBeNull();
  });

  it('shows "Video missing" in the place of a video that may not be shown', () => {
    show(<VideoRenderer config={{ video: null, autoplay: true, loop: false }} label="Our lab" />);
    expect(screen.getByRole('img', { name: 'Video missing: Our lab' })).toBeInTheDocument();
  });
});
