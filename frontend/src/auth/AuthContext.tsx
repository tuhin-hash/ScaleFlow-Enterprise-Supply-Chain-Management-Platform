import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { authApi, notificationApi } from '../api/services';
import { registerUnauthorizedHandler, tokenStorage } from '../api/http';
import type { LoginRequest, RegisterRequest, UserProfile } from '../api/types';

interface AuthContextValue {
  user: UserProfile | null;
  isAuthenticated: boolean;
  isBootstrapping: boolean;
  unreadCount: number;
  refreshUnreadCount: () => Promise<void>;
  login: (req: LoginRequest) => Promise<UserProfile>;
  register: (req: RegisterRequest) => Promise<UserProfile>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function readStoredUser(): UserProfile | null {
  try {
    const raw = tokenStorage.getUserRaw();
    if (!raw) return null;
    return JSON.parse(raw) as UserProfile;
  } catch {
    return null;
  }
}

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserProfile | null>(() => readStoredUser());
  const [isBootstrapping, setIsBootstrapping] = useState<boolean>(() =>
    Boolean(tokenStorage.getAccess())
  );
  const [unreadCount, setUnreadCount] = useState(0);

  const clearLocalSession = useCallback(() => {
    tokenStorage.clear();
    setUser(null);
    setUnreadCount(0);
  }, []);

  useEffect(() => {
    registerUnauthorizedHandler(clearLocalSession);
    return () => registerUnauthorizedHandler(null);
  }, [clearLocalSession]);

  const refreshUnreadCount = useCallback(async () => {
    if (!tokenStorage.getAccess()) {
      setUnreadCount(0);
      return;
    }
    try {
      const count = await notificationApi.unreadCount();
      setUnreadCount(count);
    } catch {
      // Non-fatal: badge keeps prior count
    }
  }, []);

  useEffect(() => {
    const token = tokenStorage.getAccess();
    if (!token) {
      setIsBootstrapping(false);
      return;
    }
    let active = true;
    authApi
      .me()
      .then((profile) => {
        if (!active) return;
        setUser(profile);
        localStorage.setItem('sf_user_profile', JSON.stringify(profile));
        void refreshUnreadCount();
      })
      .catch(() => {
        if (!active) return;
        clearLocalSession();
      })
      .finally(() => {
        if (active) setIsBootstrapping(false);
      });
    return () => {
      active = false;
    };
  }, [clearLocalSession, refreshUnreadCount]);

  useEffect(() => {
    if (!user) return;
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        void refreshUnreadCount();
      }
    }, 30000);
    return () => window.clearInterval(timer);
  }, [user, refreshUnreadCount]);

  const login = useCallback(
    async (req: LoginRequest) => {
      const res = await authApi.login(req);
      tokenStorage.setSession(res);
      setUser(res.user);
      void refreshUnreadCount();
      return res.user;
    },
    [refreshUnreadCount]
  );

  const register = useCallback(
    async (req: RegisterRequest) => {
      const res = await authApi.register(req);
      tokenStorage.setSession(res);
      setUser(res.user);
      void refreshUnreadCount();
      return res.user;
    },
    [refreshUnreadCount]
  );

  const logout = useCallback(async () => {
    const refreshToken = tokenStorage.getRefresh();
    try {
      await authApi.logout(refreshToken);
    } catch {
      // Always clear client session even if server already revoked token
    } finally {
      clearLocalSession();
    }
  }, [clearLocalSession]);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: Boolean(user),
      isBootstrapping,
      unreadCount,
      refreshUnreadCount,
      login,
      register,
      logout,
    }),
    [user, isBootstrapping, unreadCount, refreshUnreadCount, login, register, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
