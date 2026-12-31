import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ThemeProvider } from '@mui/material/styles';
import { theme } from '../../theme/theme';
import { media } from '../testing/fixtures';
import { asFile, wordDocument } from './__fixtures__/samples';
import type { WordMode, WordResult } from './ImportWordDialog';

/** Layout spec, Requirements 13.7 to 13.10: the Word import dialog and what it creates. */

const api = vi.hoisted(() => ({ uploadMedia: vi.fn(), createSection: vi.fn() }));
vi.mock('../api/endpoints', () => api);

import ImportWordDialog from './ImportWordDialog';
import { createWordSections, imageNotes } from './wordSections';

const DOCX = 'application/vnd.openxmlformats-officedocument.wordprocessingml.document';

beforeEach(() => {
  api.uploadMedia.mockReset();
  api.createSection.mockReset();
});
afterEach(() => cleanup());

function show(modes: WordMode[], extra: { error?: string | null } = {}) {
  const onImported = vi.fn();
  render(
    <ThemeProvider theme={theme}>
      <ImportWordDialog open modes={modes} onClose={() => undefined} onImported={onImported} {...extra} />
    </ThemeProvider>,
  );
  return { onImported, dialog: screen.getByRole('dialog', { name: 'Import a Word document' }) };
}

async function chooseSample(dialog: HTMLElement) {
  await userEvent.upload(within(dialog).getByLabelText('Choose a Word file'), await asFile(await wordDocument(), 'report.docx', DOCX));
  await within(dialog).findByRole('region', { name: 'Converted text' });
}

describe('ImportWordDialog', () => {
  // converting with mammoth is slow when the whole suite runs in parallel
  vi.setConfig({ testTimeout: 20_000 });

  it('shows the converted text, what was not imported and the pictures, before anything is used', async () => {
    const { dialog, onImported } = show(['replace', 'append', 'split']);
    const use = within(dialog).getByRole('button', { name: 'Put the text in the editor' });
    expect(use).toBeDisabled();
    await chooseSample(dialog);
    const text = within(dialog).getByRole('region', { name: 'Converted text' });
    expect(within(text).getByRole('heading', { name: 'Introduction' })).toBeInTheDocument();
    expect(within(dialog).getByText('2 pictures will be uploaded to the media library and not placed in the text.')).toBeInTheDocument();
    expect(within(dialog).getByText(/^Not imported: 1 footnote or endnote/)).toBeInTheDocument();
    expect(within(dialog).getByText(/Nothing is saved until you press Save section/)).toBeInTheDocument();
    expect(within(dialog).getAllByRole('radio').map((r) => (r as HTMLInputElement).value)).toEqual(['replace', 'append', 'split']);
    expect(use).toBeEnabled();
    expect(onImported).not.toHaveBeenCalled();
    expect(api.uploadMedia).not.toHaveBeenCalled();
  });

  it('names the sections a split creates', async () => {
    const { dialog } = show(['single', 'split']);
    await chooseSample(dialog);
    expect(within(dialog).getByRole('button', { name: 'Add section' })).toBeEnabled();
    await userEvent.click(within(dialog).getByRole('radio', { name: /One new section per Word heading 1/ }));
    expect(within(dialog).getByText('3 sections: "Introduction", "Results".')).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'Add 3 sections' })).toBeInTheDocument();
  });

  it('uploads the pictures the library takes, one by one, and lists the others with the reason', async () => {
    api.uploadMedia.mockImplementation(async (file: File) => media(31, { originalName: file.name }));
    const { dialog, onImported } = show(['replace', 'append', 'split']);
    await chooseSample(dialog);
    await userEvent.click(within(dialog).getByRole('radio', { name: 'Add it at the end of this section' }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Put the text in the editor' }));
    await waitFor(() => expect(onImported).toHaveBeenCalledTimes(1));
    expect(api.uploadMedia).toHaveBeenCalledTimes(1);
    const file = api.uploadMedia.mock.calls[0][0] as File;
    expect([file.name, file.type]).toEqual(['word-image-1.png', 'image/png']);
    const result = onImported.mock.calls[0][0] as WordResult;
    expect(result.mode).toBe('append');
    expect(result.uploaded.map((m) => m.originalName)).toEqual(['word-image-1.png']);
    expect(result.skipped).toEqual(['Image 2 (image/x-emf): a format the media library does not take']);
  });

  it('goes on when an upload is refused, and lists that picture', async () => {
    api.uploadMedia.mockRejectedValue(new Error('The server refused the file.'));
    const { dialog, onImported } = show(['single', 'split']);
    await chooseSample(dialog);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Add section' }));
    await waitFor(() => expect(onImported).toHaveBeenCalledTimes(1));
    const result = onImported.mock.calls[0][0] as WordResult;
    expect(result.uploaded).toEqual([]);
    expect(result.skipped[0]).toMatch(/^Image 1: /);
    expect(result.skipped).toHaveLength(2);
  });

  it('refuses a file that is not a Word document, and shows what the save answered', async () => {
    const { dialog } = show(['single'], { error: 'The tab was changed by someone else.' });
    expect(within(dialog).getByText('The tab was changed by someone else.')).toBeInTheDocument();
    await userEvent.upload(within(dialog).getByLabelText('Choose a Word file'), new File(['plain text'], 'notes.docx', { type: DOCX }));
    expect(await within(dialog).findByText(/cannot be read as a Word document/)).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'Add section' })).toBeDisabled();
  });
});

describe('createWordSections and imageNotes', () => {
  const doc = (t: string) => ({ type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text: t }] }] });
  const result = (mode: WordMode): WordResult => ({
    mode,
    imported: { doc: doc('All'), parts: [{ heading: null, doc: doc('Intro') }, { heading: 'Results', doc: doc('It worked.') }], dropped: [], images: [] },
    uploaded: [media(31, { originalName: 'word-image-1.png' })],
    skipped: ['Image 2: larger than 5 MB'],
  });

  it('creates one section with the whole text, or one per part with its heading, and returns the first id', async () => {
    let id = 70;
    api.createSection.mockImplementation(async () => ({ section: { id: ++id }, warnings: [] }));
    expect(await createWordSections(50, 'TOP', result('single'))).toBe(71);
    expect(api.createSection.mock.calls).toEqual([[50, { placement: 'TOP', heading: null, body: doc('All'), visible: true }]]);
    api.createSection.mockClear();
    expect(await createWordSections(50, 'BOTTOM', result('split'))).toBe(72);
    expect(api.createSection.mock.calls).toEqual([
      [50, { placement: 'BOTTOM', heading: null, body: doc('Intro'), visible: true }],
      [50, { placement: 'BOTTOM', heading: 'Results', body: doc('It worked.'), visible: true }],
    ]);
  });

  it('tells the Editor which pictures to place and which were not uploaded', () => {
    expect(imageNotes(result('single'))).toEqual([
      '1 picture was uploaded to the media library, not cleared and not placed: word-image-1.png. Place them with the image button, give them alt text, and ask an admin to clear them.',
      'Not uploaded: Image 2: larger than 5 MB.',
    ]);
    expect(imageNotes({ ...result('single'), uploaded: [], skipped: [] })).toEqual([]);
  });
});
