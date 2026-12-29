import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefresh } from '../api/http';
import { resetSession } from '../api/session';
import type { User } from '../api/types';
import { loginBody, mockApi } from '../testing/mockApi';
import { renderAdmin } from '../testing/renderAdmin';

const user = (id: number, over: Partial<User> = {}): User => ({
  id, email: `u${id}@example.org`, displayName: `User ${id}`, role: 'EDITOR', active: true, mustChangePassword: false, lockedUntil: null, createdAt: '2026-12-28T10:00:00Z', ...over,
});
const users = { body: { items: [user(1, { role: 'ADMIN', displayName: 'Ada Admin', email: 'admin@example.org' }), user(2)], page: 0, size: 20, totalElements: 2 } };

beforeEach(() => {
  resetSession();
  resetRefresh();
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('the Users screen', () => {
  it('creates a user and shows the temporary password once', async () => {
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('ADMIN') },
      'GET /admin/users': users,
      'POST /admin/users': { status: 201, body: { user: user(3, { email: 'new@example.org', displayName: 'New One', mustChangePassword: true }), temporaryPassword: 'Tmp-0123456789ab' } },
    });
    renderAdmin('/admin/users');
    await screen.findByText('User 2');
    await userEvent.click(screen.getByRole('button', { name: 'New user' }));
    const dialog = await screen.findByRole('dialog', { name: 'New user' });
    await userEvent.type(within(dialog).getByLabelText(/^Email/), 'new@example.org');
    await userEvent.type(within(dialog).getByLabelText(/^Name/), 'New One');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Create' }));
    const shown = await screen.findByRole('textbox', { name: 'Temporary password' });
    expect(shown).toHaveValue('Tmp-0123456789ab');
    expect(m.of('POST', '/admin/users')[0].body).toEqual({ email: 'new@example.org', displayName: 'New One', role: 'EDITOR' });
    await userEvent.click(screen.getByRole('button', { name: 'Done' }));
    await waitFor(() => expect(screen.queryByRole('textbox', { name: 'Temporary password' })).toBeNull());
  });

  it('changes a role, deactivates, and resets a password after a confirmation', async () => {
    const m = mockApi({
      'POST /auth/refresh': { body: loginBody('ADMIN') },
      'GET /admin/users': users,
      'PATCH /admin/users/2': (c) => ({ body: { user: user(2), temporaryPassword: (c.body as { resetPassword?: boolean }).resetPassword ? 'Reset-0123456789' : null } }),
    });
    renderAdmin('/admin/users');
    await userEvent.click(await screen.findByLabelText('Role of User 2'));
    await userEvent.click(await screen.findByRole('option', { name: 'Admin' }));
    await waitFor(() => expect(m.of('PATCH', '/admin/users/2')[0]?.body).toEqual({ role: 'ADMIN' }));
    const row = screen.getByText('User 2').closest('tr')!;
    await userEvent.click(within(row as HTMLElement).getByRole('button', { name: 'Deactivate' }));
    await waitFor(() => expect(m.of('PATCH', '/admin/users/2')[1]?.body).toEqual({ active: false }));
    await userEvent.click(within(row as HTMLElement).getByRole('button', { name: 'Reset password' }));
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Reset password' }));
    expect(await screen.findByRole('textbox', { name: 'Temporary password' })).toHaveValue('Reset-0123456789');
    expect(m.of('PATCH', '/admin/users/2')[2].body).toEqual({ resetPassword: true });
  });

  it('an Admin cannot deactivate the own account', async () => {
    mockApi({ 'POST /auth/refresh': { body: loginBody('ADMIN') }, 'GET /admin/users': users });
    renderAdmin('/admin/users');
    const row = (await screen.findByText('Ada Admin')).closest('tr') as HTMLElement;
    expect(within(row).getByRole('button', { name: 'Deactivate' })).toBeDisabled();
  });
});