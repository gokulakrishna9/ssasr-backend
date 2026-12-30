import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DEFAULT_LAYOUT } from '../../cms/layout/types';
import { resetRefresh } from '../api/http';
import { resetSession } from '../api/session';
import { pageDetail, pageList, pageView, sectionView, tabView } from '../testing/fixtures';
import { loginBody, mockApi, problem } from '../testing/mockApi';
import { renderAdmin } from '../testing/renderAdmin';
import { widthLabel } from './LayoutControls';

// The page editor mounts TipTap; slow when the whole suite runs in parallel.
vi.setConfig({ testTimeout: 20_000 });

beforeEach(() => {
  resetSession();
  resetRefresh();
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

const base = (role: 'ADMIN' | 'EDITOR' = 'ADMIN', detail = pageDetail()) => ({
  'POST /auth/refresh': { body: loginBody(role) },
  'GET /admin/pages/5': { body: detail },
  'GET /admin/pages': { body: pageList([detail.page]) },
});

async function openSection(id: number) {
  await screen.findByRole('button', { name: `Move Heading ${id} up` });
  await userEvent.click(document.getElementById(`section-${id}-header`)!);
  return waitFor(() => {
    const el = document.getElementById(`section-${id}-content`);
    if (!el) throw new Error('not open');
    return el;
  });
}

async function choose(container: HTMLElement, label: string, option: string) {
  await userEvent.click(within(container).getByRole('combobox', { name: label }));
  await userEvent.click(await screen.findByRole('option', { name: option }));
}

describe('section layout controls (layout spec, Requirement 10)', () => {
  it('shows the default layout as values, not as empty fields', async () => {
    mockApi(base());
    renderAdmin('/admin/pages/5');
    const details = await openSection(1);
    for (const label of ['Width on phones', 'Width on tablets', 'Width on small desktops', 'Width on large desktops']) {
      expect(within(details).getByRole('combobox', { name: label })).toHaveTextContent(widthLabel(12));
    }
    expect(within(details).getByRole('combobox', { name: 'Card style' })).toHaveTextContent('Plain (as today)');
    expect(within(details).getByRole('checkbox', { name: 'Start a new row' })).toBeChecked();
  });

  it('saves the layout with the section, and the change counts as unsaved until then', async () => {
    const m = mockApi({ ...base(), 'PUT /admin/sections/1': { body: { section: sectionView(1, { version: 3 }), warnings: [] } } });
    renderAdmin('/admin/pages/5');
    const details = await openSection(1);
    await choose(details, 'Width on small desktops', widthLabel(6));
    await choose(details, 'Width on large desktops', widthLabel(4));
    await choose(details, 'Card style', 'Raised card');
    await userEvent.click(within(details).getByRole('checkbox', { name: 'Start a new row' }));
    expect(screen.getAllByText('Not saved').length).toBeGreaterThan(0);
    await userEvent.click(within(details).getByRole('button', { name: 'Save section' }));
    await waitFor(() => expect(m.of('PUT', '/admin/sections/1')).toHaveLength(1));
    expect((m.of('PUT', '/admin/sections/1')[0].body as { layout: unknown }).layout).toEqual({ xs: 12, sm: 12, md: 6, lg: 4, newRow: false, cardStyle: 'RAISED' });
  });

  it('works with the keyboard alone', async () => {
    mockApi(base());
    renderAdmin('/admin/pages/5');
    const details = await openSection(1);
    const phone = within(details).getByRole('combobox', { name: 'Width on phones' });
    phone.focus();
    await userEvent.keyboard('{Enter}');
    await userEvent.keyboard('{ArrowDown}{Enter}');
    await waitFor(() => expect(phone).toHaveTextContent(widthLabel(11)));
  });
});

describe('tab bar style (layout spec, Requirement 10.2)', () => {
  it('is saved with the page fields', async () => {
    const m = mockApi({ ...base(), 'PUT /admin/pages/5': { body: { page: pageView({ tabStyle: 'PILLS', version: 4 }), warnings: [] } } });
    renderAdmin('/admin/pages/5');
    const form = (await screen.findByRole('heading', { name: 'Page' })).closest('div')!;
    await choose(form, 'Tab bar style', 'Rounded buttons');
    await userEvent.click(within(form).getByRole('button', { name: /save/i }));
    await waitFor(() => expect(m.of('PUT', '/admin/pages/5')).toHaveLength(1));
    expect((m.of('PUT', '/admin/pages/5')[0].body as { tabStyle: string }).tabStyle).toBe('PILLS');
  });
});

describe('built-in layout (layout spec, Requirement 14)', () => {
  const builtIn = (path = '/members') => pageDetail({ page: pageView({ path, builtInLayout: true }) });

  it('tells editors that the built-in layout is shown, and only an admin may switch it', async () => {
    mockApi(base('EDITOR', builtIn()));
    renderAdmin('/admin/pages/5');
    expect(await screen.findByText(/shows the built-in layout and text of this page/)).toBeInTheDocument();
    expect(screen.getByText(/Only an admin can switch it/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Show the sections' })).toBeNull();
  });

  it('lets an admin switch the page to its sections after confirming', async () => {
    const m = mockApi({ ...base('ADMIN', builtIn()), 'PUT /admin/pages/5/built-in-layout': { body: { page: pageView({ path: '/members', builtInLayout: false }), warnings: [] } } });
    renderAdmin('/admin/pages/5');
    await userEvent.click(await screen.findByRole('button', { name: 'Show the sections' }));
    const dialog = await screen.findByRole('dialog', { name: 'Show this page from its sections?' });
    await userEvent.click(within(dialog).getByRole('button', { name: 'Show the sections' }));
    await waitFor(() => expect(m.of('PUT', '/admin/pages/5/built-in-layout')).toHaveLength(1));
    expect(m.of('PUT', '/admin/pages/5/built-in-layout')[0].body).toEqual({ version: 3, enabled: false });
  });

  it('offers no switch on the pages whose text sits between code-driven parts', async () => {
    // The two interleaved sub-pages are Tabs now (layout spec, Requirement 17.10); /biophoton is an interleaved page.
    mockApi(base('ADMIN', builtIn('/biophoton')));
    renderAdmin('/admin/pages/5');
    expect(await screen.findByText(/mixes text and parts built in code/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Show the sections' })).toBeNull();
  });

  it('shows the error of a refused switch', async () => {
    mockApi({ ...base('ADMIN', builtIn()), 'PUT /admin/pages/5/built-in-layout': problem(409, 'Someone else changed this page.') });
    renderAdmin('/admin/pages/5');
    await userEvent.click(await screen.findByRole('button', { name: 'Show the sections' }));
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Show the sections' }));
    expect(await screen.findByText(/Someone else changed this page/)).toBeInTheDocument();
  });
});

describe('preview sizes (layout spec, Requirement 10.3)', () => {
  const laidOut = () =>
    pageDetail({ tabs: [tabView({ sections: [sectionView(1, { layout: { ...DEFAULT_LAYOUT, md: 6, lg: 6 } }), sectionView(2, { layout: { ...DEFAULT_LAYOUT, xs: 6, md: 6, lg: 6, newRow: false } })] })] });

  it('shows phone, tablet and desktop width, with the end of a 1920 x 1080 screen on desktop', async () => {
    mockApi(base('ADMIN', laidOut()));
    renderAdmin('/admin/pages/5');
    await userEvent.click(await screen.findByRole('button', { name: 'Preview' }));
    const dialog = await screen.findByRole('dialog', { name: /Preview of/ });
    const frame = () => dialog.querySelector<HTMLElement>('[data-preview-frame]')!;
    expect(frame().dataset.previewWidth).toBe('1920');
    expect(within(dialog).getByText('End of a 1920 x 1080 screen')).toBeInTheDocument();
    const desktopCells = [...dialog.querySelectorAll<HTMLElement>('[data-section-cell]')];
    expect(desktopCells[0].className).toContain('MuiGrid-grid-xs-6'); // lg width drawn as the only width

    await userEvent.click(within(dialog).getByRole('button', { name: 'Phone, 375 pixels wide' }));
    expect(frame().dataset.previewWidth).toBe('375');
    expect(within(dialog).queryByText('End of a 1920 x 1080 screen')).toBeNull();
    const phoneCells = [...dialog.querySelectorAll<HTMLElement>('[data-section-cell]')];
    expect(phoneCells[0].className).toContain('MuiGrid-grid-xs-12');
    expect(phoneCells[1].className).toContain('MuiGrid-grid-xs-6');
  });

  it('shows unsaved layout changes', async () => {
    mockApi(base());
    renderAdmin('/admin/pages/5');
    const details = await openSection(1);
    await choose(details, 'Width on large desktops', widthLabel(4));
    await userEvent.click(screen.getByRole('button', { name: 'Preview' }));
    const dialog = await screen.findByRole('dialog', { name: /Preview of/ });
    expect(dialog.querySelector('[data-section-cell]')!.className).toContain('MuiGrid-grid-xs-4');
  });
});
