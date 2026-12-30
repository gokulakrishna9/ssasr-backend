import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { theme } from '../../../theme/theme';
import type { CarouselConfig, CarouselPreset } from './presets';

/** Layout spec, Requirements 11.13 to 11.16 and 18.11: the carousel presets and their controls. */

const mocks = vi.hoisted(() => {
  const state = { index: 0, count: 0, listeners: {} as Record<string, Set<() => void>> };
  const emit = (evt: string) => state.listeners[evt]?.forEach((l) => l());
  const go = (i: number) => {
    state.index = state.count > 0 ? ((i % state.count) + state.count) % state.count : 0;
    emit('select');
  };
  const autoplayPlugin = { play: vi.fn(), stop: vi.fn() };
  const api = {
    scrollPrev: vi.fn(() => go(state.index - 1)),
    scrollNext: vi.fn(() => go(state.index + 1)),
    scrollTo: vi.fn((i: number) => go(i)),
    selectedScrollSnap: vi.fn(() => state.index),
    scrollSnapList: vi.fn(() => Array.from({ length: state.count }, (_, i) => i)),
    plugins: vi.fn(() => ({ autoplay: autoplayPlugin })),
    on: vi.fn((evt: string, cb: () => void) => {
      (state.listeners[evt] ??= new Set()).add(cb);
      return api;
    }),
    off: vi.fn((evt: string, cb: () => void) => {
      state.listeners[evt]?.delete(cb);
      return api;
    }),
  };
  return { state, api, autoplayPlugin, useEmbla: vi.fn(), autoplay: vi.fn((options: unknown) => ({ name: 'autoplay', options })) };
});
vi.mock('embla-carousel-react', () => ({
  default: (...args: unknown[]) => {
    mocks.useEmbla(...args);
    return [vi.fn(), mocks.api];
  },
}));
vi.mock('embla-carousel-autoplay', () => ({ default: mocks.autoplay }));

import CarouselRenderer from './CarouselRenderer';

const originalMatchMedia = window.matchMedia;
function reducedMotion(on: boolean) {
  window.matchMedia = ((query: string) => ({
    matches: on && query.includes('prefers-reduced-motion'),
    media: query,
    addEventListener: () => {},
    removeEventListener: () => {},
    addListener: () => {},
    removeListener: () => {},
    dispatchEvent: () => false,
    onchange: null,
  })) as unknown as typeof window.matchMedia;
}

const image = (id: number) => ({ id, kind: 'IMAGE', src: `/api/v1/media/${id}`, alt: `Image ${id}`, width: 800, height: 600 });
function config(preset: CarouselPreset, over: Partial<CarouselConfig> = {}): CarouselConfig {
  return {
    preset,
    autoplay: false,
    slides: [
      { image: image(1), caption: 'First caption', link: '/biophoton/about' },
      { image: image(2), caption: 'Second caption', link: 'https://ssasr.org/' },
      { image: image(3) },
    ],
    ...over,
  };
}

function show(c: CarouselConfig, label?: string) {
  mocks.state.count = c.slides.length;
  return render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>
        <CarouselRenderer config={c} label={label} />
      </MemoryRouter>
    </ThemeProvider>,
  );
}

const region = () => screen.getByRole('region');

beforeEach(() => {
  mocks.state.index = 0;
  mocks.state.listeners = {};
  vi.clearAllMocks();
  reducedMotion(false);
});
afterEach(() => {
  cleanup();
  window.matchMedia = originalMatchMedia;
});

describe('CarouselRenderer presets (11.13)', () => {
  it.each(['HERO', 'GALLERY', 'CARDS', 'THUMBNAILS'] as const)('%s shows every slide as a labelled group', (preset) => {
    show(config(preset), 'Pictures');
    expect(region()).toHaveAttribute('aria-roledescription', 'carousel');
    expect(region()).toHaveAttribute('aria-label', 'Pictures');
    expect(region()).toHaveAttribute('data-carousel-preset', preset);
    const slides = screen.getAllByRole('group').filter((g) => g.getAttribute('aria-roledescription') === 'slide');
    expect(slides.map((s) => s.getAttribute('aria-label'))).toEqual(['Slide 1 of 3', 'Slide 2 of 3', 'Slide 3 of 3']);
    expect(within(slides[0]).getByRole('img')).toHaveAttribute('alt', 'Image 1');
  });

  it('shows captions, and makes a slide with a link a link (inside the site through the router)', () => {
    show(config('CARDS'));
    expect(screen.getByText('First caption')).toBeInTheDocument();
    expect(screen.getByText('First caption').closest('a')).toHaveAttribute('href', '/biophoton/about');
    expect(screen.getByText('Second caption').closest('a')).toHaveAttribute('href', 'https://ssasr.org/');
    expect(screen.getByAltText('Image 3').closest('a')).toBeNull();
  });

  it('shows a row of thumbnails only for THUMBNAILS, and a thumbnail selects its slide', async () => {
    show(config('GALLERY'));
    expect(screen.queryByRole('button', { name: 'Show slide 2' })).toBeNull();
    cleanup();
    show(config('THUMBNAILS'));
    await userEvent.click(screen.getByRole('button', { name: 'Show slide 2' }));
    expect(mocks.api.scrollTo).toHaveBeenCalledWith(1);
    expect(screen.getByRole('button', { name: 'Show slide 2' })).toHaveAttribute('aria-current', 'true');
  });

  it('shows nothing without slides, and no controls for one slide', () => {
    const { container } = show(config('HERO', { slides: [] }));
    expect(container).toBeEmptyDOMElement();
    cleanup();
    show(config('HERO', { slides: [{ image: image(1) }] }));
    expect(screen.queryByRole('button', { name: 'Next slide' })).toBeNull();
  });
});

describe('CarouselRenderer controls (11.16)', () => {
  it('moves with the labelled arrow buttons and the Left and Right keys', async () => {
    show(config('CARDS'));
    await userEvent.click(screen.getByRole('button', { name: 'Next slide' }));
    expect(mocks.api.scrollNext).toHaveBeenCalledTimes(1);
    await userEvent.click(screen.getByRole('button', { name: 'Previous slide' }));
    expect(mocks.api.scrollPrev).toHaveBeenCalledTimes(1);
    fireEvent.keyDown(region(), { key: 'ArrowRight' });
    fireEvent.keyDown(region(), { key: 'ArrowLeft' });
    expect(mocks.api.scrollNext).toHaveBeenCalledTimes(2);
    expect(mocks.api.scrollPrev).toHaveBeenCalledTimes(2);
    expect(screen.getByRole('button', { name: 'Go to slide 1' })).toHaveAttribute('aria-current', 'true');
  });

  it('plays by itself at the chosen interval, stops on hover and focus, and has a Pause/Play button', async () => {
    show(config('HERO', { autoplay: true, intervalSeconds: 8 }));
    expect(mocks.autoplay).toHaveBeenCalledWith({ delay: 8000, stopOnMouseEnter: true, stopOnFocusIn: true, stopOnInteraction: false });
    await userEvent.click(screen.getByRole('button', { name: 'Pause the slideshow' }));
    expect(mocks.autoplayPlugin.stop).toHaveBeenCalled();
    await userEvent.click(screen.getByRole('button', { name: 'Play the slideshow' }));
    expect(mocks.autoplayPlugin.play).toHaveBeenCalled();
  });

  it('has no Pause button and does not play when autoplay is off', () => {
    show(config('GALLERY', { autoplay: false }));
    expect(mocks.autoplay).not.toHaveBeenCalled();
    expect(screen.queryByRole('button', { name: /slideshow/ })).toBeNull();
  });

  it('does not play by itself for a visitor who asks for reduced motion', () => {
    reducedMotion(true);
    show(config('HERO', { autoplay: true }));
    expect(mocks.autoplay).not.toHaveBeenCalled();
    expect(screen.queryByRole('button', { name: /slideshow/ })).toBeNull();
  });
});
