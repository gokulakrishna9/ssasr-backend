/** Base address of the CMS API. The default is the same origin; nginx (or the Vite proxy) forwards /api to the backend. */
export function apiBase(): string {
  const configured = import.meta.env.VITE_API_BASE_URL as string | undefined;
  return (configured && configured.trim() !== '' ? configured : '/api/v1').replace(/\/+$/, '');
}

/**
 * The CMS is on unless VITE_CMS_ENABLED is the text "false". Switching it off makes every page show its built-in
 * content at once, without a request. The test setup switches it off.
 */
export function cmsEnabled(): boolean {
  return import.meta.env.VITE_CMS_ENABLED !== 'false';
}

export const REQUEST_TIMEOUT_MS = 5000;

/** The body of an error answer (RFC 9457 application/problem+json) as the backend sends it. */
export interface Problem {
  status?: number;
  title?: string;
  detail?: string;
  correlationId?: string;
  errors?: { field: string; message: string }[];
}

export type ApiErrorKind = 'http' | 'timeout' | 'network' | 'parse';

export class ApiError extends Error {
  constructor(
    readonly kind: ApiErrorKind,
    readonly status: number | null,
    readonly problem: Problem | null,
    message: string,
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

/** The page cannot be answered by the CMS right now: show the built-in content instead (Requirement 10.3). */
export function isUnavailable(error: unknown): boolean {
  if (!(error instanceof ApiError)) return true;
  return error.kind !== 'http' || (error.status !== null && error.status >= 500);
}

export function isNotFound(error: unknown): boolean {
  return error instanceof ApiError && error.kind === 'http' && error.status === 404;
}

async function readProblem(response: Response): Promise<Problem | null> {
  try {
    const body: unknown = await response.json();
    return body && typeof body === 'object' ? (body as Problem) : null;
  } catch {
    return null;
  }
}

/**
 * GET a JSON document from the CMS API. Gives up after five seconds. Errors are always an ApiError:
 * `timeout`, `network` (no answer), `parse` (not JSON), or `http` with the status and the Problem_Response.
 */
export async function apiGet<T>(path: string, options: { timeoutMs?: number } = {}): Promise<T> {
  const controller = new AbortController();
  let timedOut = false;
  const timer = setTimeout(() => {
    timedOut = true;
    controller.abort();
  }, options.timeoutMs ?? REQUEST_TIMEOUT_MS);
  try {
    let response: Response;
    try {
      response = await fetch(`${apiBase()}${path}`, { headers: { Accept: 'application/json' }, signal: controller.signal });
    } catch {
      throw timedOut
        ? new ApiError('timeout', null, null, 'The CMS did not answer in time')
        : new ApiError('network', null, null, 'The CMS cannot be reached');
    }
    if (!response.ok) {
      const problem = await readProblem(response);
      throw new ApiError('http', response.status, problem, problem?.detail ?? `HTTP ${response.status}`);
    }
    try {
      return (await response.json()) as T;
    } catch {
      throw timedOut
        ? new ApiError('timeout', null, null, 'The CMS did not answer in time')
        : new ApiError('parse', response.status, null, 'The CMS answer is not JSON');
    }
  } finally {
    clearTimeout(timer);
  }
}