import type { PageResult } from '../../types/commerce';
import type { ApiEnvelope, RawPagePayload } from './types';
import {
  ApiError,
  BASE_URL,
  clearAuthSession,
  extractApiError,
  extractApiErrorDetails,
  formatFriendlyNetworkError,
  getStoredToken,
  parseJsonSafely,
  refreshSession,
  safeFetch
} from './session';

export {
  ApiError,
  BASE_URL,
  extractApiError,
  extractApiErrorDetails,
  formatFriendlyNetworkError,
  parseJsonSafely,
  safeFetch
};

function getAuthHeaders(isFormData = false): Record<string, string> {
  const token = getStoredToken();
  const headers: Record<string, string> = {
    Accept: 'application/json'
  };
  if (!isFormData) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  return headers;
}

function isFormDataBody(body: RequestInit['body']): boolean {
  return typeof FormData !== 'undefined' && body instanceof FormData;
}

export async function authenticatedFetch(url: string, init?: RequestInit): Promise<Response> {
  const isFormData = isFormDataBody(init?.body);
  const headers = getAuthHeaders(isFormData);
  const options: RequestInit = {
    ...init,
    headers: { ...headers, ...(init?.headers || {}) }
  };

  let res = await safeFetch(url, options);
  if (res.status === 401) {
    const newToken = await refreshSession();
    if (newToken) {
      const retryHeaders = {
        ...options.headers,
        Authorization: `Bearer ${newToken}`
      };
      res = await safeFetch(url, { ...options, headers: retryHeaders });
    }
    if (res.status === 401) {
      clearAuthSession();
      if (typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('vsat:auth-expired'));
      }
    }
  }
  return res;
}

interface RequestJsonOptions {
  auth?: boolean;
  fallbackError?: string;
}

async function executeRequest(
  url: string,
  init?: RequestInit,
  options: RequestJsonOptions = {}
): Promise<Response> {
  const useAuth = options.auth !== false;
  const isFormData = isFormDataBody(init?.body);
  const res = useAuth
    ? await authenticatedFetch(url, init)
    : await safeFetch(url, {
        ...init,
        headers: {
          Accept: 'application/json',
          ...(init?.body && !isFormData ? { 'Content-Type': 'application/json' } : {}),
          ...(init?.headers || {})
        }
      });

  if (!res.ok) {
    const fallback = options.fallbackError
      ? `${options.fallbackError.replace(/\.$/, '')} (HTTP ${res.status})`
      : `Yêu cầu thất bại (HTTP ${res.status})`;
    const details = await extractApiErrorDetails(res, fallback);
    throw new ApiError(details.message, res.status, details.code);
  }

  return res;
}

export async function requestJson<T>(
  url: string,
  init?: RequestInit,
  options: RequestJsonOptions = {}
): Promise<ApiEnvelope<T>> {
  const res = await executeRequest(url, init, options);
  return (await parseJsonSafely<ApiEnvelope<T>>(res)) ?? {};
}

export async function requestVoid(
  url: string,
  init?: RequestInit,
  options: RequestJsonOptions = {}
): Promise<void> {
  await executeRequest(url, init, options);
}

export function unwrapPageResult<TRaw, TOut = TRaw>(
  data: RawPagePayload<TRaw> | TRaw[] | null | undefined,
  defaults: { page: number; size: number; emptyTotalPages?: number },
  mapper?: (item: TRaw) => TOut
): PageResult<TOut> {
  const transform = (list: TRaw[]): TOut[] =>
    mapper ? list.map(mapper) : (list as unknown as TOut[]);

  if (Array.isArray(data)) {
    const content = transform(data);
    return {
      content,
      totalElements: content.length,
      totalPages: defaults.emptyTotalPages ?? 1,
      page: defaults.page,
      size: defaults.size
    };
  }

  if (data && Array.isArray(data.content)) {
    const content = transform(data.content);
    return {
      content,
      totalElements: Number(data.totalElements ?? content.length),
      totalPages: Number(data.totalPages ?? 1),
      page: Number(data.number ?? defaults.page),
      size: Number(data.size ?? defaults.size)
    };
  }

  return {
    content: [],
    totalElements: 0,
    totalPages: defaults.emptyTotalPages ?? 0,
    page: defaults.page,
    size: defaults.size
  };
}

export function resolveMediaUrl(url?: string | null): string | null {
  if (!url) return null;
  if (url.startsWith('/api/v1/') && BASE_URL.startsWith('http')) {
    try {
      return `${new URL(BASE_URL).origin}${url}`;
    } catch {
      return url;
    }
  }
  return url;
}

export function triggerBlobDownload(blob: Blob, filename = 'vsat_question_import_template.xlsx'): void {
  const url = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.URL.revokeObjectURL(url);
}
