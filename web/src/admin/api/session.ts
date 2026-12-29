import { useSyncExternalStore } from 'react';
import type { LoginResponse, UserSummary } from './types';

/**
 * The signed-in session. The access token lives only here, in memory (Requirement 9.2): never in localStorage, a
 * cookie or the URL. The refresh token is an HttpOnly cookie that script cannot read.
 */
export interface Session {
  status: 'unknown' | 'signedOut' | 'signedIn';
  accessToken: string | null;
  /** Epoch milliseconds when the access token expires. */
  expiresAt: number;
  mustChangePassword: boolean;
  user: UserSummary | null;
}

const SIGNED_OUT: Session = { status: 'signedOut', accessToken: null, expiresAt: 0, mustChangePassword: false, user: null };
let current: Session = { ...SIGNED_OUT, status: 'unknown' };
const listeners = new Set<() => void>();

function emit() {
  listeners.forEach((l) => l());
}

export function getSession(): Session {
  return current;
}

export function setSignedIn(response: LoginResponse, now: number = Date.now()): void {
  current = {
    status: 'signedIn',
    accessToken: response.accessToken,
    expiresAt: now + response.expiresIn * 1000,
    mustChangePassword: response.mustChangePassword,
    user: response.user,
  };
  emit();
}

export function setSignedOut(): void {
  current = SIGNED_OUT;
  emit();
}

export function setMustChangePassword(): void {
  if (current.status !== 'signedIn' || current.mustChangePassword) return;
  current = { ...current, mustChangePassword: true };
  emit();
}

export function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function useSession(): Session {
  return useSyncExternalStore(subscribe, getSession, getSession);
}

/** For tests. */
export function resetSession(): void {
  current = { ...SIGNED_OUT, status: 'unknown' };
  emit();
}