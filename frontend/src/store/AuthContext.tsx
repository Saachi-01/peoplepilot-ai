import React, { createContext, useContext, useMemo, useState } from 'react';
import { getStoredAuth, setStoredAuth } from '@/services/apiClient';
import { authService } from '@/services/authService';
import type { AuthPayload, RoleName, UserSummary } from '@/types/api';

interface AuthContextValue {
  user: UserSummary | null;
  isAuthenticated: boolean;
  login: (email: string, password: string, organizationSlug?: string) => Promise<void>;
  register: (input: {
    organizationName: string;
    organizationSlug: string;
    fullName: string;
    email: string;
    password: string;
  }) => Promise<void>;
  logout: () => void;
  hasAnyRole: (roles: RoleName[]) => boolean;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [auth, setAuth] = useState<AuthPayload | null>(() => getStoredAuth());

  const value = useMemo<AuthContextValue>(
    () => ({
      user: auth?.user ?? null,
      isAuthenticated: Boolean(auth?.accessToken),
      login: async (email, password, organizationSlug) => {
        const res = await authService.login({ email, password, organizationSlug });
        setStoredAuth(res);
        setAuth(res);
      },
      register: async (input) => {
        const res = await authService.register(input);
        setStoredAuth(res);
        setAuth(res);
      },
      logout: () => {
        setStoredAuth(null);
        setAuth(null);
      },
      hasAnyRole: (roles) => {
        const userRoles = auth?.user.roles ?? [];
        return roles.some((r) => userRoles.includes(r));
      },
    }),
    [auth]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within AuthProvider');
  }
  return ctx;
}
