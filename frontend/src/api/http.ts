import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';
import type { ApiResponse, AuthResponse } from './types';

export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL?.replace(/\/+$/, '') || 'http://localhost:8080';

const ACCESS_KEY = 'sf_access_token';
const REFRESH_KEY = 'sf_refresh_token';
const USER_KEY = 'sf_user_profile';

export const tokenStorage = {
  getAccess(): string | null {
    return localStorage.getItem(ACCESS_KEY);
  },
  getRefresh(): string | null {
    return localStorage.getItem(REFRESH_KEY);
  },
  getUserRaw(): string | null {
    return localStorage.getItem(USER_KEY);
  },
  setSession(auth: AuthResponse) {
    localStorage.setItem(ACCESS_KEY, auth.accessToken);
    localStorage.setItem(REFRESH_KEY, auth.refreshToken);
    localStorage.setItem(USER_KEY, JSON.stringify(auth.user));
  },
  clear() {
    localStorage.removeItem(ACCESS_KEY);
    localStorage.removeItem(REFRESH_KEY);
    localStorage.removeItem(USER_KEY);
  },
};

export class ApiClientError extends Error {
  status: number;
  code: string;
  details?: { field?: string; issue?: string; message?: string }[];
  correlationId?: string;
  retryAfterSeconds?: number;

  constructor(
    message: string,
    status: number,
    code = 'REQUEST_FAILED',
    details?: { field?: string; issue?: string; message?: string }[],
    correlationId?: string,
    retryAfterSeconds?: number
  ) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
    this.code = code;
    this.details = details;
    this.correlationId = correlationId;
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

function makeCorrelationId(): string {
  const rand =
    typeof crypto !== 'undefined' && 'randomUUID' in crypto
      ? crypto.randomUUID().slice(0, 12)
      : Math.random().toString(36).slice(2, 14);
  return `sf-ui-${rand}`;
}

export function extractApiError(err: unknown): ApiClientError {
  if (err instanceof ApiClientError) return err;
  if (axios.isAxiosError(err)) {
    const axiosErr = err as AxiosError<ApiResponse<unknown>>;
    const status = axiosErr.response?.status ?? 0;
    const payload = axiosErr.response?.data;
    const retryHeader = axiosErr.response?.headers?.['retry-after'];
    const retryAfterSeconds = retryHeader ? Number(retryHeader) : undefined;

    if (status === 429) {
      return new ApiClientError(
        payload?.error?.message ||
          `Rate limit reached. Please retry${retryAfterSeconds ? ` in ${retryAfterSeconds}s` : ' shortly'}.`,
        429,
        payload?.error?.code || 'RATE_LIMITED',
        undefined,
        payload?.correlationId,
        Number.isFinite(retryAfterSeconds) ? retryAfterSeconds : undefined
      );
    }

    if (payload?.error) {
      return new ApiClientError(
        payload.error.message || `Request failed (${status})`,
        status,
        payload.error.code || 'API_ERROR',
        payload.error.details ?? undefined,
        payload.correlationId
      );
    }

    if (status === 0) {
      return new ApiClientError(
        'Cannot reach ScaleFlow API Gateway (localhost:8080). Verify backend services are running.',
        0,
        'NETWORK_ERROR'
      );
    }

    return new ApiClientError(
      axiosErr.message || `Request failed (${status})`,
      status,
      `HTTP_${status}`
    );
  }
  return new ApiClientError(err instanceof Error ? err.message : 'Unexpected error', 0, 'UNKNOWN');
}

type UnauthorizedHandler = () => void;
let onUnauthorizedCallback: UnauthorizedHandler | null = null;
export function registerUnauthorizedHandler(cb: UnauthorizedHandler | null) {
  onUnauthorizedCallback = cb;
}

export const http = axios.create({
  baseURL: API_BASE_URL,
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
});

const refreshClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: 10000,
  headers: { 'Content-Type': 'application/json' },
});

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = tokenStorage.getAccess();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  if (!config.headers['X-Correlation-Id']) {
    config.headers['X-Correlation-Id'] = makeCorrelationId();
  }
  return config;
});

let refreshPromise: Promise<string | null> | null = null;

async function attemptTokenRefresh(): Promise<string | null> {
  const refreshToken = tokenStorage.getRefresh();
  if (!refreshToken) return null;
  try {
    const res = await refreshClient.post<ApiResponse<AuthResponse>>('/api/v1/auth/refresh', {
      refreshToken,
    });
    if (res.data?.success && res.data.data?.accessToken) {
      tokenStorage.setSession(res.data.data);
      return res.data.data.accessToken;
    }
    tokenStorage.clear();
    return null;
  } catch {
    tokenStorage.clear();
    return null;
  }
}

interface RetryableConfig extends InternalAxiosRequestConfig {
  _retry?: boolean;
}

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiResponse<unknown>>) => {
    const original = error.config as RetryableConfig | undefined;
    const status = error.response?.status;
    const url = original?.url || '';
    const isAuthRoute =
      url.includes('/api/v1/auth/login') ||
      url.includes('/api/v1/auth/register') ||
      url.includes('/api/v1/auth/refresh') ||
      url.includes('/api/v1/auth/logout');

    if (status === 401 && original && !original._retry && !isAuthRoute && tokenStorage.getRefresh()) {
      original._retry = true;
      if (!refreshPromise) {
        refreshPromise = attemptTokenRefresh().finally(() => {
          refreshPromise = null;
        });
      }
      const nextToken = await refreshPromise;
      if (nextToken) {
        original.headers.Authorization = `Bearer ${nextToken}`;
        return http(original);
      }
      onUnauthorizedCallback?.();
    }

    return Promise.reject(extractApiError(error));
  }
);

export function newIdempotencyKey(prefix = 'sf'): string {
  const id =
    typeof crypto !== 'undefined' && 'randomUUID' in crypto
      ? crypto.randomUUID()
      : `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
  return `${prefix}-${id}`;
}
