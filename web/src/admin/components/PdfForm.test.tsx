import { afterEach, describe, expect, it, vi } from 'vitest';
import { useState } from 'react';
import { cleanup, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ThemeProvider } from '@mui/material/styles';
import { theme } from '../../theme/theme';
import { findComponent } from '../../cms/components/registry';
import type { StoredPdfConfig } from '../../cms/components/pdf/types';
import { media } from '../testing/fixtures';

/** Layout spec, Requirements 13.15 and 18.11: the editor of a PDF section. */

const picker = vi.hoisted(() => ({ kind: '' }));
vi.mock('../api/endpoints', () => ({
  getMedia: vi.fn(async (id: number) =>
    media(id, { contentType: 'application/pdf', sizeBytes: 3 * 1024 * 1024, originalName: 'report.pdf', title: id === 7 ? null : 'Annual report', copyrightCleared: false }),
  ),
}));
vi.mock('../media/MediaPickerDialog', () => ({
  default: ({ open, onPick, kind }: { open: boolean; onPick: (m: { id: number }) => void; kind?: string }) => {
    picker.kind = kind ?? '';
    return open ? <button type="button" onClick={() => onPick({ id: 7 })}>Pick document 7</button> : null;
  },
}));

import PdfForm from './PdfForm';

let latest: StoredPdfConfig | null = null;
function Harness({ initial }: { initial: StoredPdfConfig }) {
  const [value, setValue] = useState(initial);
  latest = value;
  return <PdfForm idPrefix="p" value={value} onChange={setValue} />;
}
function show(initial: StoredPdfConfig) {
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

describe('PdfForm', () => {
  it('starts without a document at medium height, and cannot be saved until one is chosen', () => {
    const entry = findComponent('PDF')!;
    const fresh = entry.defaultConfig() as StoredPdfConfig;
    expect(fresh).toEqual({ document: null, height: 'MEDIUM' });
    expect(entry.ready(fresh)).toBe(false);
    expect(entry.ready({ ...fresh, document: 4 })).toBe(true);
    show(fresh);
    expect(screen.getByText('Choose a PDF document of the media library.')).toBeInTheDocument();
  });

  it('picks a document from the library, which offers documents only, and warns what visitors will see', async () => {
    show({ document: null, height: 'MEDIUM' });
    await userEvent.click(screen.getByRole('button', { name: 'Choose a document' }));
    expect(picker.kind).toBe('DOCUMENT');
    await userEvent.click(screen.getByRole('button', { name: 'Pick document 7' }));
    expect(latest?.document).toBe(7);
    expect(await screen.findByText('report.pdf')).toBeInTheDocument();
    expect(screen.getByText(/^PDF, 3/)).toBeInTheDocument();
    expect(screen.getByText(/visitors see "Document missing" until an admin clears it/)).toBeInTheDocument();
    expect(screen.getByText(/No title: the page cannot be published/)).toBeInTheDocument();
  });

  it('sets the height of the viewer', async () => {
    show({ document: 4, height: 'MEDIUM' });
    expect(await screen.findByText('Annual report')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('combobox', { name: 'Viewer height' }));
    await userEvent.click(within(screen.getByRole('listbox')).getByRole('option', { name: 'Tall (960 px)' }));
    expect(latest).toEqual({ document: 4, height: 'TALL' });
  });

  it('turns a stored document id into a reference for the preview', () => {
    expect(findComponent('PDF')!.toPreview({ document: 4, height: 'SHORT' })).toEqual({
      document: { id: 4, kind: 'DOCUMENT', src: '/api/v1/media/4' },
      height: 'SHORT',
    });
    expect(findComponent('PDF')!.toPreview({ document: null, height: 'SHORT' })).toEqual({ document: null, height: 'SHORT' });
  });
});
