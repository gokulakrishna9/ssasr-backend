import { createContext, useCallback, useContext, useEffect, useMemo } from 'react';
import type { ReactNode } from 'react';
import { changePassword as changePasswordCall, login as loginCall, logout as logoutCall } from '../api/endpoints';
import { refreshSession } from '../api/http';
import { getSession, setSignedIn, setSignedOut, useSession } from '../api/session';
import type { Session } from '../api/session';

/** Refresh this long before the access token expires (design: 60 seconds). */
export const REFRESH_AHEAD_MS = 60_000;

interface Auth {
  session: Session;
  isAdmin: boolean;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  changePassword: (current: string, next: string) => Promise<void>;
}

const AuthContext = createContext<Auth | null>(null);

export function useAuth(): Auth {
  const auth = useContext(AuthContext);
  if (!auth) throw new Error('useAuth needs an AuthProvider');
  return auth;
}

/**
 * The admin session (Requirement 9.2). At load it asks for a new access token with the refresh cookie, so a reload
 * keeps the Editor signed in. While signed in it refreshes the token a minute before it expires.
 */
export default function AuthProvider({ children }: { children: ReactNode }) {
  const session = useSession();

  useEffect(() => {
    if (getSession().status === 'unknown') void refreshSession().then((ok) => ok || setSignedOut());
  }, []);

  useEffect(() => {
    if (session.status !== 'signedIn') return;
    const wait = Math.max(0, session.expiresAt - Date.now() - REFRESH_AHEAD_MS);
    const timer = setTimeout(() => void refreshSession(), wait);
    return () => clearTimeout(timer);
  }, [session.status, session.expiresAt]);

  const login = useCallback(async (email: string, password: string) => {
    setSignedIn(await loginCall(email, password));
  }, []);
  const logout = useCallback(async () => {
    try {
      await logoutCall();
    } finally {
      setSignedOut();
    }
  }, []);
  const changePassword = useCallback(async (current: string, next: string) => {
    setSignedIn(await changePasswordCall(current, next));
  }, []);

  const value = useMemo<Auth>(
    () => ({ session, isAdmin: session.user?.role === 'ADMIN', login, logout, changePassword }),
    [session, login, logout, changePassword],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}