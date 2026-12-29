import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefresh } from '../api/http';
import { resetSession } from '../api/session';
import { pageDetail, pageList, pageView } from '../testing/fixtures';
import { loginBody, mockApi, problem } from '../testing/mockApi';
import { renderAdmin } from '../testing/renderAdmin';
import { actionsFor } from './PagesListScreen';

beforeEach(() => {
  resetSession();
  resetRefresh();
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const draft = pageView({ id: 7, title: 'Draft page', path: '/draft', state: 'DRAFT', version: 1 });
const published = pageView({ id: 8, title: 'Live page', path: '/live', state: 'PUBLISHED' });
const archived = pageView({ id: 9, title: 'Old page', path: '/old', state: 'ARCHIVED' });

describe('the Pages screen', () => {
  it('lists pages with their state and offers the actions of each state', async () => {
    mockApi({ 'POST /auth/refresh': { body: loginBody('ADMIN') }, 'GET /admin/pages': { body: pageList([draft, published, archived]) } });
    renderAdmin('/admin');
    const table = await screen.findByRole('table', { name: 'Pages' });
    await within(table).findByText('Draft page');
    expect(within(table).getByRole('button', { name: 'Publish Draft page' })).toBeInTheDocument();
    expect(within(table).getByRole('button', { name: 'Unpublish Live page' })).toBeInTheDocument();
    expect(within(table).getByRole('button', { name: 'Archive Live page' })).toBeInTheDocument();
    expect(within(table).getByRole('button', { name: 'Restore Old page' })).toBeInTheDocument();
    expect(within(table).queryByRole('button', { name: 'Publish Live page' })).toBeNull();
    expect(within(table).getAllByRole('button', { name: /^Delete / })).toHaveLength(3);
    expect(actionsFor('DRAFT')).toEqual(['publish']);
  });

  it('an Editor has no Delete', async () => {
    mockApi({ 'POST /auth/refresh': { body: loginBody('EDITOR') }, 'GET /admin/pages': { body: pageList([draft, published]) } });
    renderAdmin('/admin');
    await screen.findByText('Draft page');
    expect(screen.queryAllByRole('button', { name: /^Delete / })).toHaveLength(0);
  });

  it('sends the search and the filters, and goes back to the first page of results', async () => {
    const m = mockApi({ 'POST /auth/refresh': { body: loginBody('ADMIN') }, 'GET /admin/pages': { body: pageList([draft]) } });
    renderAdmin('/admin');
    await screen.findByText('Draft page');
    await userEvent.type(screen.getByLabelText('Search titles'), 'History');
    await userEvent.click(screen.getByLabelText('State'));
    await userEvent.click(await screen.findByRole('option', { name: 'Published' }));
    await userEvent.click(screen.getByLabelText('Site'));
    await userEvent.click(await screen.findByRole('option', { name: 'BioPhoton' }));
    await waitFor(() => {
      const last = m.of('GET', '/admin/pages').at(-1)!.path;
      expect(last).toContain('q=History');
      expect(last).toContain('state=PUBLISHED');
      expect(last).toContain('site=BIOPHOTON');
      expect(last).toContain('page=0');
    });
  });

  it('unpublishes with the version it shows', async () => {
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('ADMIN') },
      'GET /admin/pages': { body: pageList([published]) },
      'POST /admin/pages/8/unpublish': { body: { page: { ...published, state: 'DRAFT' }, warnings: [] } },
    });
    renderAdmin('/admin');
    await userEvent.click(await screen.findByRole('button', { name: 'Unpublish Live page' }));
    expect(await screen.findByText('"Live page" is now draft.')).toBeInTheDocument();
    expect(m.of('POST', '/admin/pages/8/unpublish')[0].body).toEqual({ version: 3 });
  });

  it('asks before deleting and deletes', async () => {
    const m = mockApi({ 'POST /auth/refresh': { body: loginBody('ADMIN') }, 'GET /admin/pages': { body: pageList([draft]) }, 'DELETE /admin/pages/7': { status: 204 } });
    renderAdmin('/admin');
    await userEvent.click(await screen.findByRole('button', { name: 'Delete Draft page' }));
    const dialog = await screen.findByRole('dialog', { name: 'Delete "Draft page"?' });
    await userEvent.click(within(dialog).getByRole('button', { name: 'Delete' }));
    await waitFor(() => expect(m.of('DELETE', '/admin/pages/7')).toHaveLength(1));
  });

  it('creates a page and opens it; a duplicate path shows beside the field', async () => {
    let tries = 0;
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('ADMIN') },
      'GET /admin/pages': { body: pageList([]) },
      'POST /admin/pages': () => (++tries === 1 ? problem(400, 'One or more fields are invalid.', { errors: [{ field: 'path', message: 'must be / or lower-case letters' }] }) : { status: 201, body: { page: draft, warnings: [] } }),
      'GET /admin/pages/7': { body: pageDetail({ page: draft }) },
    });
    const { router } = renderAdmin('/admin');
    await userEvent.click(await screen.findByRole('button', { name: 'New page' }));
    const dialog = await screen.findByRole('dialog', { name: 'New page' });
    await userEvent.type(within(dialog).getByLabelText(/^Title/), 'Draft page');
    await userEvent.type(within(dialog).getByLabelText(/^Path/), '/Bad Path');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Create' }));
    expect(await within(dialog).findByText('must be / or lower-case letters')).toBeInTheDocument();
    await userEvent.clear(within(dialog).getByLabelText(/^Path/));
    await userEvent.type(within(dialog).getByLabelText(/^Path/), '/draft');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Create' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/admin/pages/7'));
    expect(m.of('POST', '/admin/pages')[1].body).toMatchObject({ site: 'MAIN', kind: 'CONTENT', title: 'Draft page', path: '/draft', parentId: null });
  });
});

describe('publishing', () => {
  it('lists the claim terms and needs the confirmation, which it sends as acknowledgeClaims', async () => {
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('EDITOR') },
      'GET /admin/pages': { body: pageList([draft]) },
      'GET /admin/pages/7': { body: pageDetail({ page: draft, warnings: [{ term: 'clinical', field: 'heading', sectionId: 3 }] }) },
      'POST /admin/pages/7/publish': { body: { page: { ...draft, state: 'PUBLISHED' }, warnings: [] } },
    });
    renderAdmin('/admin');
    await userEvent.click(await screen.findByRole('button', { name: 'Publish Draft page' }));
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText(/"clinical" in a section heading/)).toBeInTheDocument();
    const publish = within(dialog).getByRole('button', { name: 'Publish' });
    expect(publish).toBeDisabled();
    await userEvent.click(within(dialog).getByRole('checkbox'));
    expect(publish).toBeEnabled();
    await userEvent.click(publish);
    await waitFor(() => expect(m.of('POST', '/admin/pages/7/publish')).toHaveLength(1));
    expect(m.of('POST', '/admin/pages/7/publish')[0].body).toEqual({ version: 1, acknowledgeClaims: true });
  });

  it('names the images that have no alt text when the backend refuses', async () => {
    mockApi({
      'POST /auth/refresh': { body: loginBody('EDITOR') },
      'GET /admin/pages': { body: pageList([draft]) },
      'GET /admin/pages/7': { body: pageDetail({ page: draft }) },
      'POST /admin/pages/7/publish': problem(400, 'One or more fields are invalid.', { errors: [{ field: 'media.4', message: 'Image 4 has no alt text' }] }),
    });
    renderAdmin('/admin');
    await userEvent.click(await screen.findByRole('button', { name: 'Publish Draft page' }));
    const dialog = await screen.findByRole('dialog');
    await userEvent.click(await within(dialog).findByRole('button', { name: 'Publish' }));
    expect(await within(dialog).findByText('Image 4 has no alt text')).toBeInTheDocument();
  });
});