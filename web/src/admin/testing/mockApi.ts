import { vi } from 'vitest';

/** A recorded request to the mocked API. */
export interface Call {
  method: string;
  path: string;
  body: unknown;
  auth: string | null;
}

type Answer = { status?: number; body?: unknown; headers?: Record<string, string> };
type Reply = Answer | ((call: Call) => Answer);

/**
 * Replaces fetch with a small router over "METHOD /path" keys (path without /api/v1; a key without a query matches any
 * query). An unknown request answers 500 and is listed in `unknown`, so a test sees it.
 */
export function mockApi(routes: Record<string, Reply>) {
  const calls: Call[] = [];
  const unknown: string[] = [];
  const fetchMock = vi.fn(async (url: string, init: RequestInit = {}) => {
    const full = new URL(url, 'http://localhost');
    const bare = full.pathname.replace(/^\/api\/v1/, '');
    const path = bare + full.search;
    const method = (init.method ?? 'GET').toUpperCase();
    const headers = (init.headers ?? {}) as Record<string, string>;
    let body: unknown = undefined;
    if (typeof init.body === 'string') body = JSON.parse(init.body);
    else if (init.body instanceof FormData) body = init.body;
    const call: Call = { method, path, body, auth: headers.Authorization ?? null };
    calls.push(call);
    const key = Object.keys(routes).find((k) => {
      const [m, p] = k.split(' ');
      return m === method && (p === path || (!p.includes('?') && p === bare));
    });
    if (!key) {
      unknown.push(`${method} ${path}`);
      return new Response(JSON.stringify({ status: 500 }), { status: 500 });
    }
    const route = routes[key];
    const r = typeof route === 'function' ? route(call) : route;
    const status = r.status ?? 200;
    return new Response(status === 204 ? null : JSON.stringify(r.body ?? {}), {
      status,
      headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json', ...(r.headers ?? {}) },
    });
  });
  vi.stubGlobal('fetch', fetchMock);
  return { calls, unknown, fetchMock, of: (method: string, prefix: string) => calls.filter((c) => c.method === method && c.path.startsWith(prefix)) };
}

export const loginBody = (role: 'ADMIN' | 'EDITOR' = 'ADMIN', mustChangePassword = false, expiresIn = 900) => ({
  accessToken: `token-${role}`,
  tokenType: 'Bearer',
  expiresIn,
  mustChangePassword,
  user: { id: role === 'ADMIN' ? 1 : 2, email: `${role.toLowerCase()}@example.org`, displayName: role === 'ADMIN' ? 'Ada Admin' : 'Ed Editor', role },
});

export const problem = (status: number, detail: string, extra: Record<string, unknown> = {}): Answer => ({ status, body: { status, title: 'x', detail, ...extra } });