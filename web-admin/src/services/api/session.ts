import type { ApiEnvelope, RawAuthPayload } from './types';

export const BASE_URL =
  (import.meta.env.VITE_API_URL as string | undefined) ||
  (import.meta.env.PROD
    ? 'https://vsat-compass-api.onrender.com/api/v1'
    : 'http://localhost:18080/api/v1');

const ACCESS_TOKEN_KEY = 'vsat_access_token';
const REFRESH_TOKEN_KEY = 'vsat_refresh_token';
const AUTH_USER_KEY = 'vsat_auth_user';
const LEGACY_TOKEN_KEYS = ['vsat_admin_access_token', 'vsat_student_access_token', 'vsat_web_role'];
const NETWORK_ERROR_VI = 'Không thể kết nối đến máy chủ. Vui lòng kiểm tra mạng hoặc thử lại sau.';

export type WebRole = 'ADMIN' | 'STUDENT';

export interface AuthUser {
  id: number;
  email: string;
  fullName: string;
  role: string;
  phone?: string | null;
  avatarUrl?: string | null;
  emailVerified?: boolean;
  hasGoogleLinked?: boolean;
}

export interface LoginResult {
  ok: boolean;
  user?: AuthUser;
  error?: string;
}

export class ApiError extends Error {
  readonly status: number;
  readonly code?: string;

  constructor(message: string, status: number, code?: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
  }
}

export function safeStorageGet(storage: Storage | undefined, key: string): string | null {
  if (!storage) return null;
  try {
    return storage.getItem(key);
  } catch {
    return null;
  }
}

export function safeStorageSet(storage: Storage | undefined, key: string, value: string): boolean {
  if (!storage) return false;
  try {
    storage.setItem(key, value);
    return true;
  } catch {
    return false;
  }
}

function safeStorageRemove(storage: Storage | undefined, key: string): boolean {
  if (!storage) return false;
  try {
    storage.removeItem(key);
    return true;
  } catch {
    return false;
  }
}

function getBrowserLocalStorage(): Storage | undefined {
  return typeof localStorage !== 'undefined' ? localStorage : undefined;
}

export function mapBackendRoleToWebRole(backendRole?: string | null): WebRole {
  const normalized = String(backendRole || '').toUpperCase();
  return ['SUPER_ADMIN', 'CONTENT_ADMIN', 'COLLABORATOR'].includes(normalized) ? 'ADMIN' : 'STUDENT';
}

export function getStoredToken(): string | null {
  return safeStorageGet(getBrowserLocalStorage(), ACCESS_TOKEN_KEY);
}

export function getStoredRefreshToken(): string | null {
  return safeStorageGet(getBrowserLocalStorage(), REFRESH_TOKEN_KEY);
}

export function getStoredUser(): AuthUser | null {
  const raw = safeStorageGet(getBrowserLocalStorage(), AUTH_USER_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as AuthUser;
  } catch {
    return null;
  }
}

export function setStoredUser(user: AuthUser): void {
  safeStorageSet(getBrowserLocalStorage(), AUTH_USER_KEY, JSON.stringify(user));
}

export function setAuthSession(accessToken: string, refreshToken?: string | null, user?: AuthUser | null): void {
  const storage = getBrowserLocalStorage();
  safeStorageSet(storage, ACCESS_TOKEN_KEY, accessToken);
  if (refreshToken) {
    safeStorageSet(storage, REFRESH_TOKEN_KEY, refreshToken);
  }
  if (user) {
    safeStorageSet(storage, AUTH_USER_KEY, JSON.stringify(user));
  }
  for (const legacyKey of LEGACY_TOKEN_KEYS) {
    safeStorageRemove(storage, legacyKey);
  }
}

export function clearAuthSession(): void {
  const storage = getBrowserLocalStorage();
  safeStorageRemove(storage, ACCESS_TOKEN_KEY);
  safeStorageRemove(storage, REFRESH_TOKEN_KEY);
  safeStorageRemove(storage, AUTH_USER_KEY);
  for (const legacyKey of LEGACY_TOKEN_KEYS) {
    safeStorageRemove(storage, legacyKey);
  }
}

export function formatFriendlyNetworkError(err: unknown, fallback = NETWORK_ERROR_VI): string {
  if (err instanceof Error) {
    const msg = err.message || '';
    const lower = msg.toLowerCase();
    if (
      err.name === 'TypeError' ||
      lower.includes('failed to fetch') ||
      lower.includes('networkerror') ||
      lower.includes('network request failed') ||
      lower.includes('load failed') ||
      lower.includes('fetch failed')
    ) {
      return NETWORK_ERROR_VI;
    }
    return msg || fallback;
  }
  return fallback;
}

export async function safeFetch(url: string, init?: RequestInit): Promise<Response> {
  try {
    return await fetch(url, init);
  } catch (err: unknown) {
    throw new Error(formatFriendlyNetworkError(err));
  }
}

export async function parseJsonSafely<T>(res: Response): Promise<T | null> {
  try {
    return (await res.json()) as T;
  } catch {
    return null;
  }
}

export async function extractApiErrorDetails(
  res: Response,
  fallbackMsg: string
): Promise<{ message: string; code?: string }> {
  const errJson = await parseJsonSafely<ApiEnvelope<unknown>>(res);
  return {
    message: errJson?.error?.message || errJson?.message || fallbackMsg,
    code: errJson?.error?.code
  };
}

export async function extractApiError(res: Response, fallbackMsg: string): Promise<string> {
  const details = await extractApiErrorDetails(res, fallbackMsg);
  return details.message;
}

let inFlightRefresh: Promise<string | null> | null = null;

export async function refreshSession(): Promise<string | null> {
  if (inFlightRefresh) {
    return inFlightRefresh;
  }

  inFlightRefresh = (async () => {
    const refreshToken = getStoredRefreshToken();
    if (!refreshToken) {
      clearAuthSession();
      return null;
    }
    try {
      const res = await safeFetch(`${BASE_URL}/auth/refresh`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Accept: 'application/json'
        },
        body: JSON.stringify({ refreshToken })
      });
      if (!res.ok) {
        clearAuthSession();
        return null;
      }
      const json = await parseJsonSafely<ApiEnvelope<RawAuthPayload>>(res);
      const data = json?.data;
      const newAccess: string | null = data?.accessToken || data?.token || null;
      const newRefresh: string | null = data?.refreshToken || null;
      const user: AuthUser | null = data?.user || getStoredUser();
      if (!newAccess) {
        clearAuthSession();
        return null;
      }
      setAuthSession(newAccess, newRefresh, user);
      return newAccess;
    } catch {
      return null;
    }
  })().finally(() => {
    inFlightRefresh = null;
  });

  return inFlightRefresh;
}
