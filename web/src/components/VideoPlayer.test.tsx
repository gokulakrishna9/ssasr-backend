import { render, screen } from '@testing-library/react';
import { describe, it, expect } from 'vitest';
import VideoPlayer from './VideoPlayer';

describe('VideoPlayer', () => {
  it('renders title and a video with controls and src', () => {
    const { container } = render(<VideoPlayer src="/api/v1/media/7" title="Tour" />);
    expect(screen.getByRole('heading', { name: 'Tour' })).toBeTruthy();
    const v = container.querySelector('video')!;
    expect(v.getAttribute('src')).toBe('/api/v1/media/7');
    expect(v.hasAttribute('controls')).toBe(true);
  });

  it('shows "Video missing" in the player\'s place when there is no address', () => {
    for (const src of [undefined, null, '']) {
      const { container, unmount } = render(<VideoPlayer src={src} title="Lab Tour" />);
      expect(container.querySelector('video')).toBeNull();
      expect(screen.getByRole('img', { name: 'Video missing: Lab Tour' })).toBeTruthy();
      expect(screen.getByText('Video missing')).toBeTruthy();
      expect(screen.getByRole('heading', { name: 'Lab Tour' })).toBeTruthy();
      unmount();
    }
  });
});
