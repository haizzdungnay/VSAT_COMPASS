import type { ApiEnvelope, RawAuthPayload, RawHealthPayload } from './types';
import {
  BASE_URL,
  clearAuthSession,
  extractApiError,
  getStoredRefreshToken,
  getStoredToken,
  parseJsonSafely,
  safeFetch,
  setAuthSession,
  setStoredUser,
  type AuthUser,
  type LoginResult
} from './session';
import { authenticatedFetch, requestJson, requestVoid } from './client';

const JSON_HEADERS = {
  'Content-Type': 'application/json',
  Accept: 'application/json'
} as const;

const inFlightLogins = new Map<string, Promise<LoginResult>>();

async function parseAuthResponse(
  res: Response,
  fallbackError: string,
  invalidResponseMsg: string
): Promise<LoginResult> {
  if (!res.ok) {
    return { ok: false, error: await extractApiError(res, fallbackError) };
  }
  const json = await parseJsonSafely<ApiEnvelope<RawAuthPayload>>(res);
  const data = json?.data;
  const accessToken = data?.accessToken || data?.token || null;
  const refreshToken = data?.refreshToken || null;
  const user: AuthUser | null = data?.user || null;
  if (!accessToken || !user) {
    return { ok: false, error: invalidResponseMsg };
  }
  setAuthSession(accessToken, refreshToken, user);
  return { ok: true, user };
}

export async function loginWithCredentials(email: string, password: string): Promise<LoginResult> {
  const normalizedEmail = email.toLowerCase().trim();
  const existing = inFlightLogins.get(normalizedEmail);
  if (existing) {
    return existing;
  }

  const requestPromise = (async (): Promise<LoginResult> => {
    try {
      const res = await safeFetch(`${BASE_URL}/auth/login`, {
        method: 'POST',
        headers: JSON_HEADERS,
        body: JSON.stringify({ email: normalizedEmail, password })
      });
      return await parseAuthResponse(
        res,
        'Email hoặc mật khẩu không đúng.',
        'Phản hồi đăng nhập từ máy chủ không hợp lệ.'
      );
    } catch {
      return { ok: false, error: 'Không thể kết nối đến máy chủ xác thực.' };
    }
  })().finally(() => {
    inFlightLogins.delete(normalizedEmail);
  });

  inFlightLogins.set(normalizedEmail, requestPromise);
  return requestPromise;
}

export async function fetchCurrentUser(): Promise<AuthUser | null> {
  const token = getStoredToken();
  if (!token) return null;
  try {
    const res = await authenticatedFetch(`${BASE_URL}/auth/me`);
    if (!res.ok) {
      if (res.status === 401 || res.status === 403) {
        clearAuthSession();
      }
      return null;
    }
    const json = await parseJsonSafely<ApiEnvelope<AuthUser>>(res);
    const user = json?.data ?? null;
    if (user) {
      setStoredUser(user);
    }
    return user;
  } catch {
    return null;
  }
}

export async function logoutSession(): Promise<void> {
  const refreshToken = getStoredRefreshToken();
  try {
    if (refreshToken) {
      await safeFetch(`${BASE_URL}/auth/logout`, {
        method: 'POST',
        headers: JSON_HEADERS,
        body: JSON.stringify({ refreshToken })
      });
    }
  } catch {
    // Best-effort revocation; client session is always cleared in finally.
    return;
  } finally {
    clearAuthSession();
  }
}

export async function registerAccount(payload: {
  email: string;
  password: string;
  fullName: string;
  phone?: string;
}): Promise<LoginResult> {
  try {
    const res = await safeFetch(`${BASE_URL}/auth/register`, {
      method: 'POST',
      headers: JSON_HEADERS,
      body: JSON.stringify({
        email: payload.email.toLowerCase().trim(),
        password: payload.password,
        fullName: payload.fullName.trim(),
        phone: payload.phone?.trim() || undefined
      })
    });
    return await parseAuthResponse(
      res,
      `Đăng ký tài khoản thất bại (HTTP ${res.status})`,
      'Phản hồi đăng ký từ máy chủ không hợp lệ.'
    );
  } catch {
    return { ok: false, error: 'Không thể kết nối đến máy chủ xác thực.' };
  }
}

export async function loginWithGoogle(idToken: string): Promise<LoginResult> {
  try {
    const res = await safeFetch(`${BASE_URL}/auth/google`, {
      method: 'POST',
      headers: JSON_HEADERS,
      body: JSON.stringify({
        idToken,
        deviceInfo: typeof navigator !== 'undefined' ? navigator.userAgent.slice(0, 120) : 'web'
      })
    });
    return await parseAuthResponse(
      res,
      `Đăng nhập Google thất bại (HTTP ${res.status})`,
      'Phản hồi đăng nhập Google không hợp lệ.'
    );
  } catch {
    return { ok: false, error: 'Không thể kết nối đến máy chủ xác thực Google.' };
  }
}

export async function requestPasswordReset(email: string): Promise<string> {
  const json = await requestJson<unknown>(
    `${BASE_URL}/auth/forgot-password`,
    {
      method: 'POST',
      body: JSON.stringify({ email: email.toLowerCase().trim() })
    },
    {
      auth: false,
      fallbackError: 'Không thể gửi yêu cầu đặt lại mật khẩu.'
    }
  );
  return json.message || 'Nếu email tồn tại trong hệ thống, hướng dẫn đặt lại mật khẩu đã được gửi.';
}

export async function confirmPasswordReset(payload: {
  token: string;
  newPassword: string;
}): Promise<string> {
  const json = await requestJson<unknown>(
    `${BASE_URL}/auth/reset-password`,
    {
      method: 'POST',
      body: JSON.stringify({
        token: payload.token.trim(),
        newPassword: payload.newPassword
      })
    },
    {
      auth: false,
      fallbackError: 'Đặt lại mật khẩu thất bại.'
    }
  );
  return json.message || 'Đặt lại mật khẩu thành công.';
}

export async function sendEmailVerificationOtp(): Promise<string> {
  const json = await requestJson<unknown>(
    `${BASE_URL}/auth/verify-email/send`,
    { method: 'POST' },
    { fallbackError: 'Không thể gửi mã OTP xác thực email.' }
  );
  return json.message || 'Đã gửi mã OTP xác thực tới email của bạn.';
}

export async function confirmEmailVerificationOtp(otp: string): Promise<AuthUser> {
  const json = await requestJson<AuthUser>(
    `${BASE_URL}/auth/verify-email/confirm`,
    {
      method: 'POST',
      body: JSON.stringify({ otp: otp.trim() })
    },
    { fallbackError: 'Xác thực mã OTP thất bại.' }
  );
  if (!json.data) {
    throw new Error('Phản hồi xác thực email không hợp lệ.');
  }
  setStoredUser(json.data);
  return json.data;
}

export async function updateMyProfile(payload: {
  fullName?: string;
  email?: string;
  phone?: string;
  avatarUrl?: string;
  currentPassword?: string;
}): Promise<AuthUser> {
  const json = await requestJson<AuthUser>(
    `${BASE_URL}/auth/me`,
    {
      method: 'PUT',
      body: JSON.stringify(payload)
    },
    { fallbackError: 'Không thể cập nhật hồ sơ.' }
  );
  if (!json.data) {
    throw new Error('Phản hồi cập nhật hồ sơ không hợp lệ.');
  }
  setStoredUser(json.data);
  return json.data;
}

export async function changeMyPassword(payload: {
  oldPassword: string;
  newPassword: string;
}): Promise<void> {
  await requestVoid(
    `${BASE_URL}/auth/me/password`,
    {
      method: 'PUT',
      body: JSON.stringify({
        oldPassword: payload.oldPassword,
        newPassword: payload.newPassword
      })
    },
    { fallbackError: 'Không thể đổi mật khẩu.' }
  );
}

export async function deleteMyAccount(payload: { password?: string }): Promise<void> {
  await requestVoid(
    `${BASE_URL}/auth/me`,
    {
      method: 'DELETE',
      body: JSON.stringify(payload)
    },
    { fallbackError: 'Không thể xóa tài khoản.' }
  );
  clearAuthSession();
}

export async function checkBackendHealth(): Promise<boolean> {
  try {
    const res = await safeFetch(`${BASE_URL}/actuator/health`, {
      headers: { Accept: 'application/json' }
    });
    if (!res.ok) return false;
    const json = await parseJsonSafely<RawHealthPayload>(res);
    return json?.status === 'UP';
  } catch {
    return false;
  }
}
