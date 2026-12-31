import { apiBase } from '../../cms/api/client';
import type { Problem } from '../../cms/api/client';
import { getSession, setMustChangePassword, setSignedIn, setSignedOut } from './session';
import type { LoginResponse } from './types';

export const ADMIN_TIMEOUT_MS = 30000;

/** An answer that is not 2xx, or no answer. `status` is 0 when the server did not answer. */
export class AdminApiError extends Error {
  constructor(
    readonly status: number,
    readonly problem: Problem | null,
    /** Seconds, from Retry-After (429). */
    readonly retryAfter: number | null,
    message: string,
  ) {
    super(message);
    this.name = 'AdminApiError';
  }

  /** The 400 field errors by field (a property name, or `body/<json path>` for a section body). */
  fieldErrors(): Record<string, string> {
    const out: Record<string, string> = {};
    for (const e of this.problem?.errors ?? []) if (!(e.field in out)) out[e.field] = e.message;
    return out;
  }

  get code(): string | undefined {
    const code = (this.problem as { code?: unknown } | null)?.code;
    return typeof code === 'string' ? code : undefined;
  }
}

export interface RequestOptions {
  method?: string;
  body?: unknown;
  /** A FormData body (upload): sent as multipart, not JSON. */
  form?: FormData;
  /** Send without the access token and without the 401 retry (the auth endpoints). */
  anonymous?: boolean;
  signal?: AbortSignal;
}

async function readProblem(response: Response): Promise<Problem | null> {
  try {
    const body: unknown = await response.json();
    return body && typeof body === 'object' ? (body as Problem) : null;
  } catch {
    return null;
  }
}

async function send(path: string, options: RequestOptions, token: string | null): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  let body: BodyInit | undefined;
  if (options.form) {
    body = options.form;
  } else if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.body);
  }
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), ADMIN_TIMEOUT_MS);
  options.signal?.addEventListener('abort', () => controller.abort());
  try {
    return await fetch(`${apiBase()}${path}`, {
      method: options.method ?? (body ? 'POST' : 'GET'),
      headers,
      body,
      signal: controller.signal,
      // the refresh cookie is limited to /api/v1/auth; include it also when the API is on another origin (development)
      credentials: path.startsWith('/auth/') ? 'include' : 'same-origin',
    });
  } catch {
    throw new AdminApiError(0, null, null, 'The server cannot be reached. Check the connection and try again.');
  } finally {
    clearTimeout(timer);
  }
}

async function toError(response: Response): Promise<AdminApiError> {
  const problem = await readProblem(response);
  const retry = response.headers.get('Retry-After');
  return new AdminApiError(response.status, problem, retry ? Number(retry) : null, problem?.detail ?? `HTTP ${response.status}`);
}

// ---- refresh: one at a time in this tab, and one at a time across tabs ----

let refreshing: Promise<boolean> | null = null;

/**
 * Rotates the refresh cookie and stores the new access token. A refresh token that is used twice ends every session of
 * the user (backend design), so two refreshes must never overlap: in this tab the running one is shared, and across
 * tabs the Web Locks API runs them one after the other (each tab then sends the cookie the previous one received).
 */
export function refreshSession(): Promise<boolean> {
  if (!refreshing) {
    const run = async (): Promise<boolean> => {
      try {
        const response = await send('/auth/refresh', { method: 'POST' }, null);
        if (!response.ok) {
          setSignedOut();
          return false;
        }
        setSignedIn((await response.json()) as LoginResponse);
        return true;
      } catch {
        // no answer: keep the session as it is; the next request tries again
        return getSession().status === 'signedIn';
      }
    };
    const locks = typeof navigator !== 'undefined' ? (navigator as Navigator & { locks?: LockManager }).locks : undefined;
    // LockManager.request resolves to what the callback resolves to; the DOM typing nests the promise.
    const pending: Promise<boolean> = (locks ? (locks.request('ssasr-admin-refresh', run) as unknown as Promise<boolean>) : run()).finally(() => {
      refreshing = null;
    });
    refreshing = pending;
    return pending;
  }
  return refreshing;
}

/**
 * Calls the admin API with the access token. On a 401 it refreshes once and retries once; when that fails too the
 * session ends and the screens go to the login page. A 403 that asks for a password change switches to that form.
 */
export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  let response = await send(path, options, options.anonymous ? null : getSession().accessToken);
  if (response.status === 401 && !options.anonymous) {
    if (await refreshSession()) {
      response = await send(path, options, getSession().accessToken);
    }
    if (response.status === 401) {
      setSignedOut();
    }
  }
  if (!response.ok) {
    const error = await toError(response);
    if (response.status === 403 && error.code === 'PASSWORD_CHANGE_REQUIRED') setMustChangePassword();
    throw error;
  }
  if (response.status === 204) return undefined as T;
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

/** An image file of the media library as a blob URL: the admin file needs the access token, which an <img> cannot send. */
export async function fetchImage(adminUrl: string, signal?: AbortSignal): Promise<string> {
  const path = adminUrl.replace(/^\/api\/v1/, '');
  let response = await send(path, { signal }, getSession().accessToken);
  if (response.status === 401 && (await refreshSession())) response = await send(path, { signal }, getSession().accessToken);
  if (!response.ok) throw await toError(response);
  return URL.createObjectURL(await response.blob());
}

function xhrSend<T>(path: string, file: File, token: string | null, onProgress: (fraction: number) => void): Promise<{ status: number; body: T | Problem | null }> {
  return new Promise((resolve) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', `${apiBase()}${path}`);
    xhr.setRequestHeader('Accept', 'application/json');
    xhr.setRequestHeader('Content-Type', file.type || 'application/octet-stream');
    if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable && e.total > 0) onProgress(e.loaded / e.total);
    };
    xhr.onload = () => {
      let body: T | Problem | null = null;
      try {
        body = xhr.responseText ? (JSON.parse(xhr.responseText) as T | Problem) : null;
      } catch {
        body = null;
      }
      resolve({ status: xhr.status, body });
    };
    xhr.onerror = () => resolve({ status: 0, body: null });
    xhr.onabort = () => resolve({ status: 0, body: null });
    xhr.send(file);
  });
}

/**
 * Sends a large file (a video or PDF document) as the raw request body, reporting the share sent so far (layout
 * spec, Requirement 13.18). `fetch` cannot report upload progress; XMLHttpRequest can. No timeout: a 200 MB file
 * takes as long as the connection needs. On a 401 it refreshes once and sends again.
 */
export async function uploadWithProgress<T>(path: string, file: File, onProgress: (fraction: number) => void): Promise<T> {
  let answer = await xhrSend<T>(path, file, getSession().accessToken, onProgress);
  if (answer.status === 401 && (await refreshSession())) {
    onProgress(0);
    answer = await xhrSend<T>(path, file, getSession().accessToken, onProgress);
  }
  if (answer.status === 401) setSignedOut();
  if (answer.status === 0) throw new AdminApiError(0, null, null, 'The upload stopped: the server cannot be reached. Check the connection and try again.');
  if (answer.status < 200 || answer.status >= 300) {
    const problem = answer.body as Problem | null;
    throw new AdminApiError(answer.status, problem, null, problem?.detail ?? `HTTP ${answer.status}`);
  }
  return answer.body as T;
}

/** For tests. */
export function resetRefresh(): void {
  refreshing = null;
}