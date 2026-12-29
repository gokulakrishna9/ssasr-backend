import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError, REQUEST_TIMEOUT_MS, apiBase, apiGet, cmsEnabled, isNotFound, isUnavailable } from './client';

const json = (body: unknown, init: ResponseInit = {}) =>
  new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' }, ...init });

afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
  vi.useRealTimers();
});

describe('apiGet', () => {
  it('requests the path under the base address and returns the parsed JSON', async () => {
    const fetchMock = vi.fn().mockResolvedValue(json({ id: 7 }));
    vi.stubGlobal('fetch', fetchMock);
    await expect(apiGet<{ id: number }>('/pages?path=%2Fabout')).resolves.toEqual({ id: 7 });
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/pages?path=%2Fabout');
    expect((fetchMock.mock.calls[0][1] as RequestInit).headers).toEqual({ Accept: 'application/json' });
  });

  it('uses VITE_API_BASE_URL when it is set, without a trailing slash', async () => {
    vi.stubEnv('VITE_API_BASE_URL', 'https://cms.example.org/api/v1/');
    expect(apiBase()).toBe('https://cms.example.org/api/v1');
    vi.stubEnv('VITE_API_BASE_URL', '');
    expect(apiBase()).toBe('/api/v1');
  });

  it('turns a Problem_Response into an ApiError that carries the status and the fields', async () => {
    const problem = { status: 400, title: 'Invalid request', detail: 'bad', correlationId: 'abc', errors: [{ field: 'title', message: 'must not be blank' }] };
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json(problem, { status: 400, headers: { 'Content-Type': 'application/problem+json' } })));
    const error = await apiGet('/x').catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    const api = error as ApiError;
    expect(api.kind).toBe('http');
    expect(api.status).toBe(400);
    expect(api.problem?.errors).toEqual([{ field: 'title', message: 'must not be blank' }]);
    expect(api.message).toBe('bad');
  });

  it('still gives an ApiError when an error answer is not JSON', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('<html>Bad gateway</html>', { status: 502 })));
    const error = (await apiGet('/x').catch((e: unknown) => e)) as ApiError;
    expect(error.kind).toBe('http');
    expect(error.status).toBe(502);
    expect(error.problem).toBeNull();
  });

  it('reports a network error', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
    const error = (await apiGet('/x').catch((e: unknown) => e)) as ApiError;
    expect(error.kind).toBe('network');
  });

  it('reports an answer that is not JSON', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('not json', { status: 200 })));
    const error = (await apiGet('/x').catch((e: unknown) => e)) as ApiError;
    expect(error.kind).toBe('parse');
  });

  it('gives up after five seconds and aborts the request', async () => {
    vi.useFakeTimers();
    let signal: AbortSignal | undefined;
    vi.stubGlobal(
      'fetch',
      vi.fn().mockImplementation(
        (_url: string, init: RequestInit) =>
          new Promise((_, reject) => {
            signal = init.signal ?? undefined;
            signal?.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError')));
          }),
      ),
    );
    const pending = apiGet('/x').catch((e: unknown) => e);
    await vi.advanceTimersByTimeAsync(REQUEST_TIMEOUT_MS - 1);
    expect(signal?.aborted).toBe(false);
    await vi.advanceTimersByTimeAsync(2);
    const error = (await pending) as ApiError;
    expect(error.kind).toBe('timeout');
    expect(signal?.aborted).toBe(true);
    expect(REQUEST_TIMEOUT_MS).toBe(5000);
  });
});

describe('what the page shows for an error', () => {
  const http = (status: number) => new ApiError('http', status, null, 'x');
  it('shows the built-in content when the CMS cannot answer', () => {
    expect(isUnavailable(new ApiError('timeout', null, null, 'x'))).toBe(true);
    expect(isUnavailable(new ApiError('network', null, null, 'x'))).toBe(true);
    expect(isUnavailable(new ApiError('parse', 200, null, 'x'))).toBe(true);
    expect(isUnavailable(http(500))).toBe(true);
    expect(isUnavailable(http(503))).toBe(true);
    expect(isUnavailable(new Error('other'))).toBe(true);
  });
  it('does not for an answer', () => {
    expect(isUnavailable(http(404))).toBe(false);
    expect(isUnavailable(http(400))).toBe(false);
  });
  it('recognises a 404', () => {
    expect(isNotFound(http(404))).toBe(true);
    expect(isNotFound(http(500))).toBe(false);
    expect(isNotFound(new Error('x'))).toBe(false);
  });
});

describe('cmsEnabled', () => {
  beforeEach(() => vi.unstubAllEnvs());
  it('is off in the test setup, and on unless the setting is "false"', () => {
    expect(cmsEnabled()).toBe(false);
    vi.stubEnv('VITE_CMS_ENABLED', 'true');
    expect(cmsEnabled()).toBe(true);
    vi.stubEnv('VITE_CMS_ENABLED', '');
    expect(cmsEnabled()).toBe(true);
  });
});