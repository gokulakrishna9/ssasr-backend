import { AdminApiError } from '../api/http';

/** One sentence for an error, for an Alert. Field errors are shown beside their fields; this is the rest. */
export function messageOf(error: unknown): string {
  if (!(error instanceof AdminApiError)) return 'Something went wrong. Try again.';
  switch (error.status) {
    case 0:
      return error.message;
    case 400:
      return error.problem?.errors?.length ? 'Some fields need attention.' : error.problem?.detail ?? 'The request was not accepted.';
    case 401:
      return 'Your session has ended. Sign in again.';
    case 403:
      return error.code === 'PASSWORD_CHANGE_REQUIRED' ? 'Change your password before you continue.' : 'You do not have permission to do this.';
    case 404:
      return 'This item no longer exists. It may have been deleted.';
    case 409:
      return error.problem?.detail ?? 'The change conflicts with the current state.';
    case 413:
      return 'The file is too large. Images may be at most 5 MB.';
    case 429:
      return `Too many attempts. Try again in ${waitText(error.retryAfter)}.`;
    default:
      return error.problem?.correlationId
        ? `The server could not do this. Quote this reference if you report it: ${error.problem.correlationId}.`
        : 'The server could not do this. Try again later.';
  }
}

export function waitText(seconds: number | null): string {
  if (!seconds || seconds <= 0) return 'a few minutes';
  if (seconds < 90) return `${seconds} seconds`;
  return `${Math.ceil(seconds / 60)} minutes`;
}

export function fieldErrorsOf(error: unknown): Record<string, string> {
  return error instanceof AdminApiError && error.status === 400 ? error.fieldErrors() : {};
}

/** A 409 for an out-of-date `version`: the backend's message for it. */
export function isStale(error: unknown): boolean {
  return error instanceof AdminApiError && error.status === 409 && /changed this record/i.test(error.problem?.detail ?? '');
}

export function isForbidden(error: unknown): boolean {
  return error instanceof AdminApiError && error.status === 403;
}