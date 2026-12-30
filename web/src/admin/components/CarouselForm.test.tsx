import { afterEach, describe, expect, it, vi } from 'vitest';
import { useState } from 'react';
import { cleanup, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ThemeProvider } from '@mui/material/styles';
import { theme } from '../../theme/theme';
import type { StoredCarouselConfig } from '../../cms/components/carousel/presets';
import { findComponent } from '../../cms/components/registry';
import { media } from '../testing/fixtures';

/** Layout spec, Requirements 11.13 to 11.15 and 18.11: the carousel's editor form. */

vi.mock('../api/endpoints', () => ({ getMedia: vi.fn(async (id: number) => media(id, { altText: id === 9 ? null : `Alt ${id}` })) }));
vi.mock('../common/useAuthedImage', () => ({ default: () => null }));
vi.mock('../media/MediaPickerDialog', () => ({
  default: ({ open, onPick }: { open: boolean; onPick: (m: { id: number }) => void }) =>
    open ? (
      <div role="dialog" aria-label="Picker">
        <button type="button" onClick={() => onPick({ id: 7 })}>Pick image 7</button>
        <button type="button" onClick={() => onPick({ id: 9 })}>Pick image 9</button>
      </div>
    ) : null,
}));

import CarouselForm from './CarouselForm';

let latest: StoredCarouselConfig | null = null;
function Harness({ initial }: { initial: StoredCarouselConfig }) {
  const [value, setValue] = useState(initial);
  latest = value;
  return <CarouselForm idPrefix="t" value={value} onChange={(v) => setValue(v)} />;
}

function show(initial: StoredCarouselConfig) {
  latest = null;
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <ThemeProvider theme={theme}>
      <QueryClientProvider client={client}>
        <Harness initial={initial} />
      </QueryClientProvider>
    </ThemeProvider>,
  );
}

const twoSlides: StoredCarouselConfig = { preset: 'CARDS', autoplay: false, slides: [{ image: 1, caption: 'One' }, { image: 2 }] };

afterEach(() => cleanup());

describe('CarouselForm', () => {
  it('starts a new carousel empty, and it cannot be saved without an image', () => {
    const entry = findComponent('CAROUSEL')!;
    const fresh = entry.defaultConfig() as StoredCarouselConfig;
    expect(fresh).toEqual({ preset: 'GALLERY', autoplay: true, slides: [] });
    expect(entry.ready(fresh)).toBe(false);
    show(fresh);
    expect(screen.getByText('Add at least one image.')).toBeInTheDocument();
  });

  it('adds images from the media library as slides', async () => {
    show(twoSlides);
    await userEvent.click(screen.getByRole('button', { name: 'Add an image' }));
    await userEvent.click(screen.getByRole('button', { name: 'Pick image 7' }));
    expect(latest?.slides.map((s) => s.image)).toEqual([1, 2, 7]);
    expect(screen.getByText('Slides (3 of at most 20)')).toBeInTheDocument();
  });

  it('warns when a picked image has no alt text, because the page then cannot be published', async () => {
    show(twoSlides);
    await userEvent.click(screen.getByRole('button', { name: 'Add an image' }));
    await userEvent.click(screen.getByRole('button', { name: 'Pick image 9' }));
    expect(await screen.findByText('No alt text: the page cannot be published.')).toBeInTheDocument();
  });

  it('edits captions and links, moves and removes slides', async () => {
    show(twoSlides);
    await userEvent.type(screen.getByRole('textbox', { name: 'Caption of slide 2' }), 'Two');
    await userEvent.type(screen.getByRole('textbox', { name: 'Link of slide 2' }), '/contact');
    expect(latest?.slides[1]).toEqual({ image: 2, caption: 'Two', link: '/contact' });
    await userEvent.click(screen.getByRole('button', { name: 'Move slide 2 up' }));
    expect(latest?.slides.map((s) => s.image)).toEqual([2, 1]);
    expect(screen.getByRole('button', { name: 'Move slide 1 up' })).toBeDisabled();
    await userEvent.click(screen.getByRole('button', { name: 'Remove slide 1' }));
    expect(latest?.slides.map((s) => s.image)).toEqual([1]);
  });

  it('takes the autoplay default of the chosen preset, and the interval only while autoplay is on', async () => {
    show(twoSlides);
    expect(screen.queryByRole('combobox', { name: 'Seconds per slide' })).toBeNull();
    await userEvent.click(screen.getByRole('combobox', { name: 'Carousel type' }));
    await userEvent.click(await screen.findByRole('option', { name: /^Hero/ }));
    expect(latest).toMatchObject({ preset: 'HERO', autoplay: true });
    await userEvent.click(screen.getByRole('combobox', { name: 'Seconds per slide' }));
    await userEvent.click(await screen.findByRole('option', { name: '8' }));
    expect(latest?.intervalSeconds).toBe(8);
    await userEvent.click(screen.getByRole('checkbox', { name: 'Move on by itself' }));
    expect(latest?.autoplay).toBe(false);
    expect(latest).not.toHaveProperty('intervalSeconds');
  });

  it('offers every preset', async () => {
    show(twoSlides);
    await userEvent.click(screen.getByRole('combobox', { name: 'Carousel type' }));
    const list = await screen.findByRole('listbox');
    expect(within(list).getAllByRole('option').map((o) => o.textContent?.split(':')[0])).toEqual(['Hero', 'Gallery', 'Cards', 'Thumbnails']);
  });
});
