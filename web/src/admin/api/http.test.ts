import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { loginBody, mockApi, problem } from '../testing/mockApi';
import { AdminApiError, api, refreshSession, resetRefresh } from './http';
import { getSession, resetSession, setSignedIn } from './session';

beforeEach(() => {
  resetSession();
  resetRefresh();
});
afterEach(() => vi.unstubAllGlobals());

describe('api', () => {
  it('sends the access token, JSON, and the auth cookie only to /auth', async () => {
    setSignedIn(loginBody('ADMIN'));
    const m = mockApi({ 'PUT /admin/pages/1': { body: { ok: true } }, 'POST /auth/logout': { status: 204 } });
    await expect(api('/admin/pages/1', { method: 'PUT', body: { a: 1 } })).resolves.toEqual({ ok: true });
    const [, init] = m.fetchMock.mock.calls[0] as [string, RequestInit];
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer token-ADMIN');
    expect((init.headers as Record<string, string>)['Content-Type']).toBe('application/json');
    expect(init.credentials).toBe('same-origin');
    await api('/auth/logout', { method: 'POST', anonymous: true });
    const [, logoutInit] = m.fetchMock.mock.calls[1] as [string, RequestInit];
    expect(logoutInit.credentials).toBe('include');
    expect((logoutInit.headers as Record<string, string>).Authorization).toBeUndefined();
  });

  it('on a 401 refreshes once and retries once with the new token', async () => {
    setSignedIn(loginBody('ADMIN'));
    let first = true;
    const m = mockApi({
      'GET /admin/pages': (c) => (first ? ((first = false), { status: 401 }) : c.auth === 'Bearer fresh' ? { body: { items: [] } } : { status: 401 }),
      'POST /auth/refresh': { body: { ...loginBody('ADMIN'), accessToken: 'fresh' } },
    });
    await expect(api('/admin/pages')).resolves.toEqual({ items: [] });
    expect(m.of('POST', '/auth/refresh')).toHaveLength(1);
    expect(m.of('GET', '/admin/pages').map((c) => c.auth)).toEqual(['Bearer token-ADMIN', 'Bearer fresh']);
    expect(getSession().accessToken).toBe('fresh');
  });

  it('ends the session when the refresh fails or the retry is refused again', async () => {
    setSignedIn(loginBody('ADMIN'));
    mockApi({ 'GET /admin/pages': { status: 401 }, 'POST /auth/refresh': { status: 401 } });
    await expect(api('/admin/pages')).rejects.toMatchObject({ status: 401 });
    expect(getSession().status).toBe('signedOut');

    setSignedIn(loginBody('ADMIN'));
    resetRefresh();
    const m = mockApi({ 'GET /admin/pages': { status: 401 }, 'POST /auth/refresh': { body: loginBody('ADMIN') } });
    await expect(api('/admin/pages')).rejects.toBeInstanceOf(AdminApiError);
    expect(m.of('GET', '/admin/pages')).toHaveLength(2); // one retry, not more
    expect(getSession().status).toBe('signedOut');
  });

  it('runs one refresh for several requests that got a 401 at the same time', async () => {
    setSignedIn(loginBody('ADMIN'));
    let release: () => void = () => {};
    const gate = new Promise<void>((r) => (release = r));
    const m = mockApi({
      'GET /admin/a': (c) => (c.auth === 'Bearer fresh' ? { body: 'a' } : { status: 401 }),
      'GET /admin/b': (c) => (c.auth === 'Bearer fresh' ? { body: 'b' } : { status: 401 }),
    });
    const original = m.fetchMock.getMockImplementation()!;
    m.fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (String(url).endsWith('/auth/refresh')) {
        m.calls.push({ method: 'POST', path: '/auth/refresh', body: undefined, auth: null });
        await gate;
        return new Response(JSON.stringify({ ...loginBody('ADMIN'), accessToken: 'fresh' }), { status: 200 });
      }
      return original(url, init);
    });
    const both = Promise.all([api('/admin/a'), api('/admin/b')]);
    await new Promise((r) => setTimeout(r, 10));
    release();
    await expect(both).resolves.toEqual(['a', 'b']);
    expect(m.calls.filter((c) => c.path === '/auth/refresh')).toHaveLength(1);
  });

  it('keeps the session when the refresh gets no answer', async () => {
    setSignedIn(loginBody('ADMIN'));
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    await expect(refreshSession()).resolves.toBe(true);
    expect(getSession().status).toBe('signedIn');
  });

  it('switches to the password form on a 403 that asks for it', async () => {
    setSignedIn(loginBody('ADMIN'));
    mockApi({ 'GET /admin/pages': problem(403, 'Change your password before you continue.', { code: 'PASSWORD_CHANGE_REQUIRED' }) });
    await expect(api('/admin/pages')).rejects.toMatchObject({ status: 403, code: 'PASSWORD_CHANGE_REQUIRED' });
    expect(getSession().mustChangePassword).toBe(true);
  });

  it('carries the field errors of a 400 and the wait of a 429', async () => {
    mockApi({
      'POST /admin/pages': problem(400, 'One or more fields are invalid.', { errors: [{ field: 'path', message: 'bad path' }, { field: 'path', message: 'second' }, { field: 'title', message: 'required' }] }),
      'POST /auth/login': { ...problem(429, 'Too many'), headers: { 'Retry-After': '840' } },
    });
    const e = (await api('/admin/pages', { method: 'POST', body: {} }).catch((x: unknown) => x)) as AdminApiError;
    expect(e.fieldErrors()).toEqual({ path: 'bad path', title: 'required' });
    const l = (await api('/auth/login', { method: 'POST', body: {}, anonymous: true }).catch((x: unknown) => x)) as AdminApiError;
    expect(l.status).toBe(429);
    expect(l.retryAfter).toBe(840);
  });

  it('reports no answer as status 0, and an empty 204 as undefined', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    await expect(api('/admin/pages')).rejects.toMatchObject({ status: 0 });
    mockApi({ 'DELETE /admin/pages/3': { status: 204 } });
    await expect(api('/admin/pages/3', { method: 'DELETE' })).resolves.toBeUndefined();
  });
});