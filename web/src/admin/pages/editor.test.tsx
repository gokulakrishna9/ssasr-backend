import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefresh } from '../api/http';
import { resetSession } from '../api/session';
import { pageDetail, pageList, pageView, sectionView, tabView } from '../testing/fixtures';
import { loginBody, mockApi, problem } from '../testing/mockApi';
import { renderAdmin } from '../testing/renderAdmin';
import { EMPTY_DOC } from './drafts';
import { previewTabs } from './PagePreview';
import { moved } from './SectionList';

// These tests mount the TipTap editor and type into it, which is slow when the whole suite runs in parallel.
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

/** Opens a section by its id and returns its heading field. */
async function openSection(id: number) {
  // wait until the page is loaded
  await screen.findByRole('button', { name: `Move Heading ${id} up` });
  const summary = document.getElementById(`section-${id}-header`)!;
  await userEvent.click(summary);
  const details = await waitFor(() => {
    const el = document.getElementById(`section-${id}-content`);
    if (!el) throw new Error('not open');
    return el;
  });
  return within(details).getByLabelText(/^Heading/);
}
const navLink = (name: string) => within(screen.getByRole('navigation', { name: 'Admin' })).getByRole('link', { name });

describe('sections', () => {
  it('saves a section with the version it was loaded with, and marks unsaved changes', async () => {
    const m = mockApi({ ...base(), 'PUT /admin/sections/1': { body: { section: sectionView(1, { heading: 'New heading', version: 3 }), warnings: [] } } });
    renderAdmin('/admin/pages/5');
    const heading = await openSection(1);
    await userEvent.clear(heading);
    await userEvent.type(heading, 'New heading');
    expect(screen.getAllByText('Not saved').length).toBeGreaterThan(0);
    expect(screen.getByText(/You have changes that are not saved/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Save section' }));
    await waitFor(() => expect(m.of('PUT', '/admin/sections/1')).toHaveLength(1));
    expect(m.of('PUT', '/admin/sections/1')[0].body).toEqual({ version: 2, placement: 'TOP', heading: 'New heading', body: sectionView(1).body, visible: true, layout: sectionView(1).layout });
  });

  it('shows the claim terms of a saved section', async () => {
    mockApi({ ...base(), 'PUT /admin/sections/1': { body: { section: sectionView(1), warnings: [{ term: 'patent', field: 'body', sectionId: 1 }] } } });
    renderAdmin('/admin/pages/5');
    const heading = await openSection(1);
    await userEvent.type(heading, '!');
    await userEvent.click(screen.getByRole('button', { name: 'Save section' }));
    expect(await screen.findByText(/"patent" in a section text/)).toBeInTheDocument();
  });

  it('shows a body error with its path beside the editor', async () => {
    mockApi({ ...base(), 'PUT /admin/sections/1': problem(400, 'One or more fields are invalid.', { errors: [{ field: 'body/content/0/content/0/marks/0/attrs/href', message: 'address not allowed' }] }) });
    renderAdmin('/admin/pages/5');
    const heading = await openSection(1);
    await userEvent.type(heading, '!');
    await userEvent.click(screen.getByRole('button', { name: 'Save section' }));
    expect(await screen.findByText('address not allowed (at content/0/content/0/marks/0/attrs/href)')).toBeInTheDocument();
  });

  it('after a 409 keeps the text to copy and reloads on request', async () => {
    const m = mockApi({ ...base(), 'PUT /admin/sections/1': problem(409, 'Someone else changed this record. Reload it and apply your change again.') });
    renderAdmin('/admin/pages/5');
    const heading = await openSection(1);
    await userEvent.clear(heading);
    await userEvent.type(heading, 'My own words');
    await userEvent.click(screen.getByRole('button', { name: 'Save section' }));
    expect(await screen.findByText('Someone else changed this')).toBeInTheDocument();
    expect((screen.getByLabelText('Your text') as HTMLTextAreaElement).value).toContain('My own words');
    const gets = m.of('GET', '/admin/pages/5').length;
    await userEvent.click(screen.getByRole('button', { name: 'Reload' }));
    await waitFor(() => expect(m.of('GET', '/admin/pages/5').length).toBeGreaterThan(gets));
  });

  it('moves a section with the arrow buttons and sends the whole new order', async () => {
    const m = mockApi({ ...base(), 'PUT /admin/tabs/50/sections/order': { body: [] } });
    renderAdmin('/admin/pages/5');
    await userEvent.click(await screen.findByRole('button', { name: 'Move Heading 2 up' }));
    await waitFor(() => expect(m.of('PUT', '/admin/tabs/50/sections/order')).toHaveLength(1));
    expect(m.of('PUT', '/admin/tabs/50/sections/order')[0].body).toEqual({ placement: 'TOP', ids: [2, 1, 3] });
    expect(screen.getByRole('button', { name: 'Move Heading 2 up' })).toBeDisabled(); // now the first
    expect(moved([1, 2, 3], 3, 1)).toEqual([1, 2, 3]);
    expect(moved([1, 2, 3], 1, 1)).toEqual([2, 1, 3]);
  });

  it('adds a text section to the placement', async () => {
    const created = sectionView(9, { heading: null });
    const m = mockApi({ ...base(), 'POST /admin/tabs/50/sections': { status: 201, body: { section: created, warnings: [] } } });
    renderAdmin('/admin/pages/5');
    // Updated in place for the layout spec (Requirement 11.9): "Add section" is a menu of Text and the component types.
    await userEvent.click(await screen.findByRole('button', { name: /^Add section/ }));
    await userEvent.click(await screen.findByRole('menuitem', { name: 'Text' }));
    await waitFor(() => expect(m.of('POST', '/admin/tabs/50/sections')).toHaveLength(1));
    expect(m.of('POST', '/admin/tabs/50/sections')[0].body).toEqual({ placement: 'TOP', heading: null, body: { type: 'doc', content: [{ type: 'paragraph' }] }, visible: true });
  });

  it('shows two groups and a position select on a tab with code-driven parts', async () => {
    const detail = pageDetail({ tabs: [tabView({ hasCodeContent: true, sections: [sectionView(1), sectionView(2, { placement: 'BOTTOM' })] })] });
    mockApi(base('ADMIN', detail));
    renderAdmin('/admin/pages/5');
    expect(await screen.findByRole('region', { name: 'Sections before the built-in parts' })).toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'Sections after the built-in parts' })).toBeInTheDocument();
    await openSection(1);
    expect(screen.getByLabelText('Position')).toBeInTheDocument();
  });

  it('an Editor cannot delete sections or tabs', async () => {
    mockApi(base('EDITOR'));
    renderAdmin('/admin/pages/5');
    await openSection(1);
    expect(screen.queryByRole('button', { name: 'Delete section' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Delete tab' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Delete page' })).toBeNull();
  });
});

describe('tabs', () => {
  it('the last tab cannot be deleted; with two it can, after a confirmation', async () => {
    mockApi(base());
    renderAdmin('/admin/pages/5');
    expect(await screen.findByRole('button', { name: 'Delete tab' })).toBeDisabled();
    cleanup();
    const two = pageDetail({ tabs: [tabView(), tabView({ id: 51, slug: 'more', title: 'More', sortOrder: 20, sections: [] })] });
    const m = mockApi({ ...base('ADMIN', two), 'DELETE /admin/tabs/50': { status: 204 } });
    renderAdmin('/admin/pages/5');
    const del = await screen.findByRole('button', { name: 'Delete tab' });
    expect(del).toBeEnabled();
    await userEvent.click(del);
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Delete' }));
    await waitFor(() => expect(m.of('DELETE', '/admin/tabs/50')).toHaveLength(1));
  });

  it('moves a tab and sends the order of all tabs', async () => {
    const two = pageDetail({ tabs: [tabView(), tabView({ id: 51, slug: 'more', title: 'More', sortOrder: 20, sections: [] })] });
    const m = mockApi({ ...base('ADMIN', two), 'PUT /admin/pages/5/tabs/order': { body: [] } });
    renderAdmin('/admin/pages/5');
    await userEvent.click(await screen.findByRole('tab', { name: 'More' }));
    await userEvent.click(screen.getByRole('button', { name: 'Move tab More left' }));
    await waitFor(() => expect(m.of('PUT', '/admin/pages/5/tabs/order')[0]?.body).toEqual({ ids: [51, 50] }));
  });

  it('adds a tab at most ten times', async () => {
    const tabs = Array.from({ length: 10 }, (_, i) => tabView({ id: 50 + i, slug: `t${i}`, title: `T${i}`, sections: [] }));
    mockApi(base('ADMIN', pageDetail({ tabs })));
    renderAdmin('/admin/pages/5');
    expect(await screen.findByRole('button', { name: 'Add tab' })).toBeDisabled();
  });
});

describe('the page', () => {
  it('saves the page fields with their version', async () => {
    const m = mockApi({ ...base(), 'PUT /admin/pages/5': { body: { page: pageView({ title: 'About us', version: 4 }), warnings: [] } } });
    renderAdmin('/admin/pages/5');
    const title = await screen.findByLabelText(/^Title/);
    await userEvent.clear(title);
    await userEvent.type(title, 'About us');
    await userEvent.click(screen.getByRole('button', { name: 'Save page' }));
    await waitFor(() => expect(m.of('PUT', '/admin/pages/5')).toHaveLength(1));
    expect(m.of('PUT', '/admin/pages/5')[0].body).toEqual({
      version: 3, site: 'MAIN', path: '/about', parentId: null, title: 'About us', menuLabel: 'About', showInMenu: true, sortOrder: 20, metaDescription: 'About the society', tabStyle: 'STANDARD',
    });
  });

  it('a menu group shows only the page form', async () => {
    const group = pageDetail({ page: pageView({ kind: 'GROUP', path: '/biophoton/about' }), tabs: [] });
    mockApi(base('ADMIN', group));
    renderAdmin('/admin/pages/5');
    expect(await screen.findByText(/A menu group has no text/)).toBeInTheDocument();
    expect(screen.queryByRole('tablist', { name: 'Tabs of the page' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Preview' })).toBeNull();
  });

  it('says when the site keeps the built-in layout of the page (its builtInLayout setting, layout spec 14)', async () => {
    mockApi(base('ADMIN', pageDetail({ page: pageView({ path: '/members', builtInLayout: true }) })));
    renderAdmin('/admin/pages/5');
    expect(await screen.findByText(/shows the built-in layout and text of this page/)).toBeInTheDocument();
    cleanup();
    mockApi(base('ADMIN', pageDetail({ page: pageView({ path: '/about' }) })));
    renderAdmin('/admin/pages/5');
    await screen.findByRole('heading', { name: 'About SSASR', level: 1 });
    expect(screen.queryByText(/shows the built-in layout and text/)).toBeNull();
  });

  it('shows the claim terms of the page', async () => {
    mockApi(base('ADMIN', pageDetail({ warnings: [{ term: 'validated', field: 'title', sectionId: null }] })));
    renderAdmin('/admin/pages/5');
    expect(await screen.findByText(/"validated" in the page title/)).toBeInTheDocument();
  });

  it('asks before leaving with unsaved changes, and stays when the Editor says no', async () => {
    mockApi(base());
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const { router } = renderAdmin('/admin/pages/5');
    const title = await screen.findByLabelText(/^Title/);
    await userEvent.type(title, '!');
    await userEvent.click(navLink('Pages'));
    expect(confirm).toHaveBeenCalledWith('You have changes that are not saved. Leave this page and lose them?');
    expect(router.state.location.pathname).toBe('/admin/pages/5');
    confirm.mockReturnValue(true);
    await userEvent.click(navLink('Pages'));
    await waitFor(() => expect(router.state.location.pathname).toBe('/admin'));
  });

  it('does not ask when nothing changed', async () => {
    mockApi(base());
    const confirm = vi.spyOn(window, 'confirm');
    const { router } = renderAdmin('/admin/pages/5');
    await screen.findByLabelText(/^Title/);
    await userEvent.click(navLink('Pages'));
    await waitFor(() => expect(router.state.location.pathname).toBe('/admin'));
    expect(confirm).not.toHaveBeenCalled();
  });
});

describe('preview', () => {
  it('shows what a visitor would see, with the unsaved text', () => {
    const detail = pageDetail({
      tabs: [
        tabView({ sections: [sectionView(1, { placement: 'BOTTOM' }), sectionView(2), sectionView(3, { visible: false })] }),
        tabView({ id: 51, slug: 'hidden', visible: false }),
      ],
    });
    const drafts = new Map([[2, { heading: 'Draft heading', body: sectionView(2).body ?? EMPTY_DOC, visible: true, placement: 'TOP' as const, layout: sectionView(2).layout }]]);
    const tabs = previewTabs(detail, drafts);
    expect(tabs.map((t) => t.slug)).toEqual(['main']);
    expect(tabs[0].sections.map((s) => [s.id, s.heading])).toEqual([[2, 'Draft heading'], [1, 'Heading 1']]);
  });
});