import { act, cleanup, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefresh } from '../api/http';
import { getSession, resetSession, setSignedIn } from '../api/session';
import { loginBody, mockApi, problem } from '../testing/mockApi';
import { pageList, pageView } from '../testing/fixtures';
import { renderAdmin } from '../testing/renderAdmin';
import { REFRESH_AHEAD_MS } from './AuthProvider';

const lists = { 'GET /admin/pages': { body: pageList([pageView()]) } };

beforeEach(() => {
  resetSession();
  resetRefresh();
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

describe('signing in', () => {
  it('restores the session from the refresh cookie at load', async () => {
    const m = mockApi({ 'POST /auth/refresh': { body: loginBody('ADMIN') }, ...lists });
    renderAdmin('/admin');
    expect(await screen.findByRole('heading', { name: 'Pages', level: 1 })).toBeInTheDocument();
    expect(m.of('POST', '/auth/refresh')).toHaveLength(1);
    expect(m.of('GET', '/admin/pages')[0].auth).toBe('Bearer token-ADMIN');
  });

  it('sends a visitor without a session to the login page and back after signing in', async () => {
    const m = mockApi({ 'POST /auth/refresh': { status: 401 }, 'POST /auth/login': { body: loginBody('EDITOR') }, 'GET /admin/media': { body: { items: [], page: 0, size: 24, totalElements: 0 } } });
    const { router } = renderAdmin('/admin/media');
    expect(await screen.findByRole('heading', { name: 'SSASR content management' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/admin/login');
    await userEvent.type(screen.getByLabelText(/Email/), 'editor@example.org');
    await userEvent.type(screen.getByLabelText(/^Password/), 'secret-password-1');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Media', level: 1 })).toBeInTheDocument();
    expect(m.of('POST', '/auth/login')[0].body).toEqual({ email: 'editor@example.org', password: 'secret-password-1' });
    expect(getSession().accessToken).toBe('token-EDITOR');
  });

  it('shows one message for a wrong password and the wait after too many attempts', async () => {
    let attempt = 0;
    mockApi({
      'POST /auth/refresh': { status: 401 },
      'POST /auth/login': () => (++attempt === 1 ? problem(401, 'Email or password is incorrect.') : { ...problem(429, 'Too many'), headers: { 'Retry-After': '840' } }),
    });
    renderAdmin('/admin/login');
    await userEvent.type(await screen.findByLabelText(/Email/), 'a@example.org');
    await userEvent.type(screen.getByLabelText(/^Password/), 'wrong-one');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Email or password is incorrect.');
    expect(screen.getByLabelText(/^Password/)).toHaveValue(''); // the password is not kept
    await userEvent.type(screen.getByLabelText(/^Password/), 'wrong-two');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Too many attempts. Try again in 14 minutes.')).toBeInTheDocument();
  });

  it('asks for a new password first when the account has a temporary one', async () => {
    const m = mockApi({ 'POST /auth/refresh': { body: loginBody('EDITOR', true) }, 'POST /auth/change-password': { body: loginBody('EDITOR', false) }, ...lists });
    renderAdmin('/admin');
    expect(await screen.findByRole('heading', { name: 'Choose a new password' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Pages' })).toBeNull();
    const button = screen.getByRole('button', { name: 'Change password' });
    await userEvent.type(screen.getByLabelText(/Current password/), 'temporary-one-1');
    await userEvent.type(screen.getByLabelText(/^New password/), 'short');
    expect(screen.getByText('At least 12 characters')).toBeInTheDocument();
    expect(button).toBeDisabled();
    await userEvent.clear(screen.getByLabelText(/^New password/));
    await userEvent.type(screen.getByLabelText(/^New password/), 'a-long-new-password');
    await userEvent.type(screen.getByLabelText(/Repeat the new password/), 'a-long-new-passwordX');
    expect(screen.getByText('The two passwords differ')).toBeInTheDocument();
    expect(button).toBeDisabled();
    await userEvent.clear(screen.getByLabelText(/Repeat the new password/));
    await userEvent.type(screen.getByLabelText(/Repeat the new password/), 'a-long-new-password');
    await userEvent.click(button);
    expect(await screen.findByRole('heading', { name: 'Pages', level: 1 })).toBeInTheDocument();
    expect(m.of('POST', '/auth/change-password')[0].body).toEqual({ currentPassword: 'temporary-one-1', newPassword: 'a-long-new-password' });
  });

  it('refreshes the token a minute before it expires', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const m = mockApi({ 'POST /auth/refresh': { body: loginBody('ADMIN', false, 900) }, ...lists });
    act(() => setSignedIn(loginBody('ADMIN', false, 120)));
    renderAdmin('/admin');
    await screen.findByRole('heading', { name: 'Pages', level: 1 });
    expect(m.of('POST', '/auth/refresh')).toHaveLength(0);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(120_000 - REFRESH_AHEAD_MS + 50);
    });
    expect(m.of('POST', '/auth/refresh')).toHaveLength(1);
  });

  it('goes to the login page when a request is refused and the refresh fails', async () => {
    mockApi({ 'POST /auth/refresh': { status: 401 }, 'GET /admin/pages': { status: 401 } });
    act(() => setSignedIn(loginBody('ADMIN')));
    renderAdmin('/admin');
    expect(await screen.findByRole('heading', { name: 'SSASR content management' })).toBeInTheDocument();
  });

  it('signs out', async () => {
    const m = mockApi({ 'POST /auth/refresh': { body: loginBody('ADMIN') }, 'POST /auth/logout': { status: 204 }, ...lists });
    renderAdmin('/admin');
    await screen.findByRole('heading', { name: 'Pages', level: 1 });
    await userEvent.click(screen.getByRole('button', { name: 'Sign out' }));
    expect(await screen.findByRole('heading', { name: 'SSASR content management' })).toBeInTheDocument();
    expect(m.of('POST', '/auth/logout')).toHaveLength(1);
    expect(getSession().accessToken).toBeNull();
  });
});

describe('roles', () => {
  it('an Editor sees no Users link and is sent away from /admin/users', async () => {
    mockApi({ 'POST /auth/refresh': { body: loginBody('EDITOR') }, ...lists });
    const { router } = renderAdmin('/admin/users');
    await screen.findByRole('heading', { name: 'Pages', level: 1 });
    expect(router.state.location.pathname).toBe('/admin');
    expect(screen.queryByRole('link', { name: 'Users' })).toBeNull();
  });

  it('an Admin sees the Users screen', async () => {
    mockApi({ 'POST /auth/refresh': { body: loginBody('ADMIN') }, 'GET /admin/users': { body: { items: [], page: 0, size: 20, totalElements: 0 } } });
    renderAdmin('/admin/users');
    expect(await screen.findByRole('heading', { name: 'Users', level: 1 })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Users' })).toBeInTheDocument();
  });

  it('marks the admin area noindex', async () => {
    mockApi({ 'POST /auth/refresh': { status: 401 } });
    renderAdmin('/admin/login');
    await screen.findByRole('heading', { name: 'SSASR content management' });
    await waitFor(() => expect(document.head.querySelector('meta[name="robots"]')?.getAttribute('content')).toBe('noindex, nofollow'));
  });
});