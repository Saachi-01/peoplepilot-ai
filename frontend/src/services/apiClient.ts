import type { ApiResponse, AuthPayload } from '@/types/api';

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? '/api';
const STORAGE_KEY = 'peoplepilot_auth';

export class ApiClientError extends Error {
  readonly code: string;
  readonly status: number;
  readonly fieldErrors?: Record<string, string>;

  constructor(message: string, code: string, status: number, fieldErrors?: Record<string, string>) {
    super(message);
    this.code = code;
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

export function getStoredAuth(): AuthPayload | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    return raw ? (JSON.parse(raw) as AuthPayload) : null;
  } catch {
    return null;
  }
}

export function setStoredAuth(payload: AuthPayload | null): void {
  if (!payload) {
    localStorage.removeItem(STORAGE_KEY);
  } else {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
  }
}

let refreshPromise: Promise<AuthPayload | null> | null = null;

async function refreshAccessToken(): Promise<AuthPayload | null> {
  const current = getStoredAuth();
  if (!current?.refreshToken) {
    return null;
  }

  if (!refreshPromise) {
    refreshPromise = (async () => {
      try {
        const res = await fetch(`${API_BASE}/auth/refresh`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken: current.refreshToken }),
        });
        if (!res.ok) {
          setStoredAuth(null);
          return null;
        }
        const json = (await res.json()) as ApiResponse<AuthPayload>;
        if (!json.success || !json.data) {
          setStoredAuth(null);
          return null;
        }
        setStoredAuth(json.data);
        return json.data;
      } catch {
        setStoredAuth(null);
        return null;
      } finally {
        refreshPromise = null;
      }
    })();
  }
  return refreshPromise;
}

export async function apiFetch<T>(
  path: string,
  options: RequestInit & { skipAuth?: boolean } = {}
): Promise<T> {
  const { skipAuth = false, headers, ...rest } = options;
  const auth = getStoredAuth();

  const buildHeaders = (token?: string) => {
    const h = new Headers(headers);
    if (!h.has('Content-Type') && rest.body && !(rest.body instanceof FormData)) {
      h.set('Content-Type', 'application/json');
    }
    if (!skipAuth && token) {
      h.set('Authorization', `Bearer ${token}`);
    }
    return h;
  };

  let res = await fetch(`${API_BASE}${path}`, {
    ...rest,
    headers: buildHeaders(auth?.accessToken),
  });

  if (res.status === 401 && !skipAuth && auth?.refreshToken) {
    const refreshed = await refreshAccessToken();
    if (refreshed?.accessToken) {
      res = await fetch(`${API_BASE}${path}`, {
        ...rest,
        headers: buildHeaders(refreshed.accessToken),
      });
    }
  }

  const json = (await res.json().catch(() => null)) as ApiResponse<T> | null;
  if (!res.ok || !json || !json.success) {
    const err = json?.error;
    throw new ApiClientError(
      err?.message ?? `Request failed (${res.status})`,
      err?.code ?? 'HTTP_ERROR',
      res.status,
      err?.fieldErrors
    );
  }

  return json.data as T;
}
