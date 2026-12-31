import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefresh } from '../api/http';
import { resetSession } from '../api/session';
import { asFile, wordDocument } from '../importers/__fixtures__/samples';
import { media, pageDetail, pageList, sectionView, tabView } from '../testing/fixtures';
import { loginBody, mockApi } from '../testing/mockApi';
import { renderAdmin } from '../testing/renderAdmin';

/** Layout spec, Requirement 13.10: the three ways a Word document goes into the page editor. */

vi.mock('../common/useAuthedImage', () => ({ default: () => null }));
// The page editor mounts TipTap and the import runs mammoth; slow when the whole suite runs in parallel.
vi.setConfig({ testTimeout: 30_000 });

beforeEach(() => {
  resetSession();
  resetRefresh();
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

const DOCX = 'application/vnd.openxmlformats-officedocument.wordprocessingml.document';
const detail = pageDetail({ tabs: [tabView({ sections: [sectionView(1)] })] });
let nextId = 80;
const base = {
  'POST /auth/refresh': { body: loginBody('EDITOR') },
  'GET /admin/pages/5': { body: detail },
  'GET /admin/pages': { body: pageList([detail.page]) },
  'POST /admin/media': { status: 201, body: media(31, { originalName: 'word-image-1.png' }) },
  'POST /admin/tabs/50/sections': () => ({ status: 201, body: { section: sectionView(++nextId), warnings: [] } }),
  'PUT /admin/sections/1': { body: { section: { ...sectionView(1), version: 3 }, warnings: [] } },
};

async function importInto(dialog: HTMLElement, mode: RegExp | string) {
  await userEvent.upload(within(dialog).getByLabelText('Choose a Word file'), await asFile(await wordDocument(), 'report.docx', DOCX));
  await within(dialog).findByRole('region', { name: 'Converted text' });
  await userEvent.click(within(dialog).getByRole('radio', { name: mode }));
}

async function openSection1() {
  await userEvent.click(await screen.findByText('Heading 1'));
  return waitFor(() => {
    const el = document.getElementById('section-1-content');
    if (!el) throw new Error('not open');
    return el;
  });
}

describe('Word import in the page editor', () => {
  it('replaces the text of a section as unsaved text, which Save section then saves', async () => {
    const m = mockApi(base);
    renderAdmin('/admin/pages/5');
    const details = await openSection1();
    await userEvent.click(within(details).getByRole('button', { name: 'Import Word document' }));
    const dialog = await screen.findByRole('dialog', { name: 'Import a Word document' });
    await importInto(dialog, "Replace this section's text");
    await userEvent.click(within(dialog).getByRole('button', { name: 'Put the text in the editor' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());

    expect(m.of('POST', '/admin/tabs/50/sections')).toHaveLength(0);
    expect(m.of('PUT', '/admin/sections/1')).toHaveLength(0);
    expect(screen.getByText('Not saved')).toBeInTheDocument();
    expect(within(details).getByText(/1 picture was uploaded to the media library/)).toBeInTheDocument();
    expect(within(details).getByText(/Not uploaded: Image 2/)).toBeInTheDocument();

    await userEvent.click(within(details).getByRole('button', { name: 'Save section' }));
    await waitFor(() => expect(m.of('PUT', '/admin/sections/1')).toHaveLength(1));
    const body = JSON.stringify((m.of('PUT', '/admin/sections/1')[0].body as { body: unknown }).body);
    expect(body).toContain('Introduction');
    expect(body).not.toContain('Body 1');
  });

  it('adds the text at the end of a section', async () => {
    const m = mockApi(base);
    renderAdmin('/admin/pages/5');
    const details = await openSection1();
    await userEvent.click(within(details).getByRole('button', { name: 'Import Word document' }));
    const dialog = await screen.findByRole('dialog', { name: 'Import a Word document' });
    await importInto(dialog, 'Add it at the end of this section');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Put the text in the editor' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    await userEvent.click(within(details).getByRole('button', { name: 'Save section' }));
    await waitFor(() => expect(m.of('PUT', '/admin/sections/1')).toHaveLength(1));
    const body = JSON.stringify((m.of('PUT', '/admin/sections/1')[0].body as { body: unknown }).body);
    expect(body.indexOf('Body 1')).toBeGreaterThanOrEqual(0);
    expect(body.indexOf('Introduction')).toBeGreaterThan(body.indexOf('Body 1'));
  });

  it('creates one section per Word heading 1 from "Add section"', async () => {
    const m = mockApi(base);
    renderAdmin('/admin/pages/5');
    await userEvent.click(await screen.findByRole('button', { name: /^Add section/ }));
    await userEvent.click(await screen.findByRole('menuitem', { name: 'Import Word document' }));
    const dialog = await screen.findByRole('dialog', { name: 'Import a Word document' });
    await importInto(dialog, /One new section per Word heading 1/);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Add 3 sections' }));
    await waitFor(() => expect(m.of('POST', '/admin/tabs/50/sections')).toHaveLength(3));
    expect(m.of('POST', '/admin/tabs/50/sections').map((c) => (c.body as { heading: string | null }).heading)).toEqual([null, 'Introduction', 'Results']);
    expect(m.of('POST', '/admin/media')).toHaveLength(1);
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(await screen.findByText(/1 picture was uploaded to the media library/)).toBeInTheDocument();
  });
});
