import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  authApi,
  clearStoredSession,
  getStoredSession,
  saveStoredSession,
  setUnauthorizedHandler,
} from '../api/client';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [session, setSession] = useState(() => getStoredSession());

  const logout = useCallback(() => {
    clearStoredSession();
    setSession(null);
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(() => {
      clearStoredSession();
      setSession(null);
    });
    return () => setUnauthorizedHandler(null);
  }, []);

  const login = useCallback(async (credentials) => {
    const res = await authApi.login(credentials);
    saveStoredSession(res.accessToken, res.user);
    setSession({ token: res.accessToken, user: res.user });
    return res;
  }, []);

  const register = useCallback(async (payload, organizerSecret) => {
    const res = await authApi.register(payload, organizerSecret);
    saveStoredSession(res.accessToken, res.user);
    setSession({ token: res.accessToken, user: res.user });
    return res;
  }, []);

  const value = useMemo(
    () => ({
      token: session?.token || null,
      user: session?.user || null,
      isAuthenticated: Boolean(session?.token && session?.user),
      isUser: session?.user?.role === 'USER',
      isOrganizer: session?.user?.role === 'ORGANIZER',
      login,
      register,
      logout,
    }),
    [session, login, register, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
