import { apiFetch } from '@/services/apiClient';
import type { AuthPayload, UserSummary } from '@/types/api';

export const authService = {
  login: (payload: { email: string; password: string; organizationSlug?: string }) =>
    apiFetch<AuthPayload>('/auth/login', {
      method: 'POST',
      body: JSON.stringify(payload),
      skipAuth: true,
    }),

  register: (payload: {
    organizationName: string;
    organizationSlug: string;
    fullName: string;
    email: string;
    password: string;
  }) =>
    apiFetch<AuthPayload>('/auth/register', {
      method: 'POST',
      body: JSON.stringify(payload),
      skipAuth: true,
    }),

  me: () => apiFetch<UserSummary>('/auth/me'),
};
