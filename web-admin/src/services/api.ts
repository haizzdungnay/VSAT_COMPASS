import type {
  ExamItem,
  ExamDetail,
  QuestionPickerItem,
  FullQuestionItem,
  BlueprintItem,
  ExamVariantItem,
  ExamQuestionDetail,
  QuestionImportResult,
  ExamScheduleItem,
  ScoringProfileItem,
  SubjectTopicItem
} from '../types/exam';
import { getExpectedVsatDuration } from '../types/exam';
import type {
  PublicExamSummary,
  PublicExamWindow,
  StartSessionPayload,
  StudentSessionInfo,
  StudentQuestionContent,
  SaveSessionAnswerPayload,
  SaveAnswerResult,
  SubmitAnswerPayload,
  SessionAnswerKeysData,
  AiExplanationPayload,
  AiExplanationResponse,
  StudentTicketPayload,
  StudentTicketResult,
  AdmissionPredictionRequest,
  AdmissionPredictionItem,
  AdmissionPredictionResponse,
  SessionViolationPayload,
  SessionViolationResponse,
  SessionAudioPlayResponse
} from '../types/student-cbt';
import type {
  AdminPackagePayload,
  AdminPackageUpdateRequest,
  AuditLogItem,
  PackageDetailItem,
  PackageSummaryItem,
  PageResult,
  PaymentOrderItem,
  TransactionItem,
  UserExamAccessItem
} from '../types/commerce';

const BASE_URL = (import.meta.env.VITE_API_URL as string | undefined) || (import.meta.env.PROD ? 'https://vsat-compass-api.onrender.com/api/v1' : 'http://localhost:18080/api/v1');
const ACCESS_TOKEN_KEY = 'vsat_access_token';
const REFRESH_TOKEN_KEY = 'vsat_refresh_token';
const AUTH_USER_KEY = 'vsat_auth_user';
const LEGACY_TOKEN_KEYS = ['vsat_admin_access_token', 'vsat_student_access_token', 'vsat_web_role'];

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

export const SUBJECTS = [
  { id: 1, code: 'MATH' as const, name: 'Toán học' },
  { id: 2, code: 'ENG' as const, name: 'Tiếng Anh' },
  { id: 3, code: 'PHY' as const, name: 'Vật lí' },
  { id: 4, code: 'CHEM' as const, name: 'Hóa học' },
  { id: 5, code: 'BIO' as const, name: 'Sinh học' },
  { id: 6, code: 'HIS' as const, name: 'Lịch sử' },
  { id: 7, code: 'GEO' as const, name: 'Địa lí' },
  { id: 8, code: 'LIT' as const, name: 'Ngữ văn' }
];

export function getSubjectNameById(id: number): string {
  const s = SUBJECTS.find(sub => sub.id === id);
  return s ? s.name : `Môn #${id}`;
}

export function mapBackendRoleToWebRole(backendRole?: string | null): WebRole {
  const normalized = String(backendRole || '').toUpperCase();
  return ['SUPER_ADMIN', 'CONTENT_ADMIN', 'COLLABORATOR'].includes(normalized) ? 'ADMIN' : 'STUDENT';
}

export function getStoredToken(): string | null {
  try {
    return localStorage.getItem(ACCESS_TOKEN_KEY);
  } catch {
    return null;
  }
}

export function getStoredRefreshToken(): string | null {
  try {
    return localStorage.getItem(REFRESH_TOKEN_KEY);
  } catch {
    return null;
  }
}

export function getStoredUser(): AuthUser | null {
  try {
    const raw = localStorage.getItem(AUTH_USER_KEY);
    if (!raw) return null;
    return JSON.parse(raw) as AuthUser;
  } catch {
    return null;
  }
}

export function setAuthSession(accessToken: string, refreshToken?: string | null, user?: AuthUser | null): void {
  try {
    localStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
    if (refreshToken) {
      localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
    }
    if (user) {
      localStorage.setItem(AUTH_USER_KEY, JSON.stringify(user));
    }
    for (const legacyKey of LEGACY_TOKEN_KEYS) {
      localStorage.removeItem(legacyKey);
    }
  } catch {
    // ignore storage quota errors
  }
}

export function clearAuthSession(): void {
  try {
    localStorage.removeItem(ACCESS_TOKEN_KEY);
    localStorage.removeItem(REFRESH_TOKEN_KEY);
    localStorage.removeItem(AUTH_USER_KEY);
    for (const legacyKey of LEGACY_TOKEN_KEYS) {
      localStorage.removeItem(legacyKey);
    }
  } catch {
    // ignore
  }
}

const inFlightLogins = new Map<string, Promise<LoginResult>>();
let inFlightRefresh: Promise<string | null> | null = null;

export async function loginWithCredentials(
  email: string,
  password: string
): Promise<LoginResult> {
  const normalizedEmail = email.toLowerCase().trim();
  const dedupeKey = normalizedEmail;
  const existing = inFlightLogins.get(dedupeKey);
  if (existing) {
    return existing;
  }

  const requestPromise = (async (): Promise<LoginResult> => {
    try {
      const res = await fetch(`${BASE_URL}/auth/login`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Accept': 'application/json'
        },
        body: JSON.stringify({ email: normalizedEmail, password })
      });
      const json = await res.json().catch(() => null);
      if (!res.ok) {
        const message = json?.error?.message || json?.message || 'Email hoặc mật khẩu không đúng.';
        return { ok: false, error: message };
      }
      const data = json?.data;
      const accessToken: string | null = data?.accessToken || data?.token || null;
      const refreshToken: string | null = data?.refreshToken || null;
      const user: AuthUser | null = data?.user || null;
      if (!accessToken || !user) {
        return { ok: false, error: 'Phản hồi đăng nhập từ máy chủ không hợp lệ.' };
      }
      setAuthSession(accessToken, refreshToken, user);
      return { ok: true, user };
    } catch {
      return { ok: false, error: 'Không thể kết nối đến máy chủ xác thực.' };
    }
  })().finally(() => {
    inFlightLogins.delete(dedupeKey);
  });

  inFlightLogins.set(dedupeKey, requestPromise);
  return requestPromise;
}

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
      const res = await fetch(`${BASE_URL}/auth/refresh`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Accept': 'application/json'
        },
        body: JSON.stringify({ refreshToken })
      });
      if (!res.ok) {
        clearAuthSession();
        return null;
      }
      const json = await res.json().catch(() => null);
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
    const json = await res.json().catch(() => null);
    const user: AuthUser | null = json?.data || null;
    if (user) {
      try {
        localStorage.setItem(AUTH_USER_KEY, JSON.stringify(user));
      } catch {
        // ignore
      }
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
      await fetch(`${BASE_URL}/auth/logout`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Accept': 'application/json'
        },
        body: JSON.stringify({ refreshToken })
      });
    }
  } catch {
    // Best-effort revocation; always clear client session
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
    const res = await fetch(`${BASE_URL}/auth/register`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Accept': 'application/json'
      },
      body: JSON.stringify({
        email: payload.email.toLowerCase().trim(),
        password: payload.password,
        fullName: payload.fullName.trim(),
        phone: payload.phone?.trim() || undefined
      })
    });
    const json = await res.json().catch(() => null);
    if (!res.ok) {
      const message = json?.error?.message || json?.message || `Đăng ký tài khoản thất bại (HTTP ${res.status})`;
      return { ok: false, error: message };
    }
    const data = json?.data;
    const accessToken: string | null = data?.accessToken || data?.token || null;
    const refreshToken: string | null = data?.refreshToken || null;
    const user: AuthUser | null = data?.user || null;
    if (!accessToken || !user) {
      return { ok: false, error: 'Phản hồi đăng ký từ máy chủ không hợp lệ.' };
    }
    setAuthSession(accessToken, refreshToken, user);
    return { ok: true, user };
  } catch {
    return { ok: false, error: 'Không thể kết nối đến máy chủ xác thực.' };
  }
}

export async function loginWithGoogle(idToken: string): Promise<LoginResult> {
  try {
    const res = await fetch(`${BASE_URL}/auth/google`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Accept': 'application/json'
      },
      body: JSON.stringify({
        idToken,
        deviceInfo: typeof navigator !== 'undefined' ? navigator.userAgent.slice(0, 120) : 'web'
      })
    });
    const json = await res.json().catch(() => null);
    if (!res.ok) {
      const message = json?.error?.message || json?.message || `Đăng nhập Google thất bại (HTTP ${res.status})`;
      return { ok: false, error: message };
    }
    const data = json?.data;
    const accessToken: string | null = data?.accessToken || data?.token || null;
    const refreshToken: string | null = data?.refreshToken || null;
    const user: AuthUser | null = data?.user || null;
    if (!accessToken || !user) {
      return { ok: false, error: 'Phản hồi đăng nhập Google không hợp lệ.' };
    }
    setAuthSession(accessToken, refreshToken, user);
    return { ok: true, user };
  } catch {
    return { ok: false, error: 'Không thể kết nối đến máy chủ xác thực Google.' };
  }
}

const NETWORK_ERROR_VI = 'Không thể kết nối đến máy chủ. Vui lòng kiểm tra mạng hoặc thử lại sau.';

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

async function safeFetch(url: string, init?: RequestInit): Promise<Response> {
  try {
    return await fetch(url, init);
  } catch (err: unknown) {
    throw new Error(formatFriendlyNetworkError(err));
  }
}

export async function requestPasswordReset(email: string): Promise<string> {
  const res = await safeFetch(`${BASE_URL}/auth/forgot-password`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Accept': 'application/json'
    },
    body: JSON.stringify({ email: email.toLowerCase().trim() })
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể gửi yêu cầu đặt lại mật khẩu (HTTP ${res.status})`));
  }
  const json = await res.json().catch(() => null);
  return json?.message || 'Nếu email tồn tại trong hệ thống, hướng dẫn đặt lại mật khẩu đã được gửi.';
}

export async function confirmPasswordReset(payload: {
  token: string;
  newPassword: string;
}): Promise<string> {
  const res = await safeFetch(`${BASE_URL}/auth/reset-password`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Accept': 'application/json'
    },
    body: JSON.stringify({
      token: payload.token.trim(),
      newPassword: payload.newPassword
    })
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Đặt lại mật khẩu thất bại (HTTP ${res.status})`));
  }
  const json = await res.json().catch(() => null);
  return json?.message || 'Đặt lại mật khẩu thành công.';
}

export async function sendEmailVerificationOtp(): Promise<string> {
  const res = await authenticatedFetch(`${BASE_URL}/auth/verify-email/send`, {
    method: 'POST'
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể gửi mã OTP xác thực email (HTTP ${res.status})`));
  }
  const json = await res.json().catch(() => null);
  return json?.message || 'Đã gửi mã OTP xác thực tới email của bạn.';
}

export async function confirmEmailVerificationOtp(otp: string): Promise<AuthUser> {
  const res = await authenticatedFetch(`${BASE_URL}/auth/verify-email/confirm`, {
    method: 'POST',
    body: JSON.stringify({ otp: otp.trim() })
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Xác thực mã OTP thất bại (HTTP ${res.status})`));
  }
  const json = await res.json();
  const updated = json?.data as AuthUser | undefined;
  if (!updated) {
    throw new Error('Phản hồi xác thực email không hợp lệ.');
  }
  try {
    localStorage.setItem(AUTH_USER_KEY, JSON.stringify(updated));
  } catch {
    // ignore
  }
  return updated;
}

export async function updateMyProfile(payload: {
  fullName?: string;
  email?: string;
  phone?: string;
  avatarUrl?: string;
  currentPassword?: string;
}): Promise<AuthUser> {
  const res = await authenticatedFetch(`${BASE_URL}/auth/me`, {
    method: 'PUT',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể cập nhật hồ sơ (HTTP ${res.status})`));
  }
  const json = await res.json();
  const updated = json?.data as AuthUser | undefined;
  if (!updated) {
    throw new Error('Phản hồi cập nhật hồ sơ không hợp lệ.');
  }
  try {
    localStorage.setItem(AUTH_USER_KEY, JSON.stringify(updated));
  } catch {
    // ignore storage errors
  }
  return updated;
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

export async function changeMyPassword(payload: {
  oldPassword: string;
  newPassword: string;
}): Promise<void> {
  const res = await authenticatedFetch(`${BASE_URL}/auth/me/password`, {
    method: 'PUT',
    body: JSON.stringify({
      oldPassword: payload.oldPassword,
      newPassword: payload.newPassword
    })
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể đổi mật khẩu (HTTP ${res.status})`));
  }
}

export async function deleteMyAccount(payload: { password?: string }): Promise<void> {
  const res = await authenticatedFetch(`${BASE_URL}/auth/me`, {
    method: 'DELETE',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể xóa tài khoản (HTTP ${res.status})`));
  }
  clearAuthSession();
}

export async function checkBackendHealth(): Promise<boolean> {
  try {
    const res = await fetch(`${BASE_URL}/actuator/health`, {
      headers: { Accept: 'application/json' }
    });
    if (!res.ok) return false;
    const json = await res.json().catch(() => null);
    return json?.status === 'UP';
  } catch {
    return false;
  }
}

export interface AdminStats {
  pendingQuestions: number;
  revenueToday: number;
  errorTickets: number;
  totalExams: number;
  totalUsers: number;
  totalSessionsToday: number;
  sessionsLast7Days: number[];
}

export async function fetchAdminStats(): Promise<AdminStats> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/stats`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải thống kê hệ thống (HTTP ${res.status})`));
  }
  const json = await res.json();
  const d = json?.data;
  if (!d) {
    throw new Error('Phản hồi thống kê hệ thống không hợp lệ.');
  }
  return {
    pendingQuestions: Number(d.pending_questions ?? d.pendingQuestions ?? 0),
    revenueToday: Number(d.revenue_today ?? d.revenueToday ?? 0),
    errorTickets: Number(d.error_tickets ?? d.errorTickets ?? 0),
    totalExams: Number(d.total_exams ?? d.totalExams ?? 0),
    totalUsers: Number(d.total_users ?? d.totalUsers ?? 0),
    totalSessionsToday: Number(d.total_sessions_today ?? d.totalSessionsToday ?? 0),
    sessionsLast7Days: Array.isArray(d.sessions_last_7_days ?? d.sessionsLast7Days)
      ? (d.sessions_last_7_days ?? d.sessionsLast7Days).map((n: unknown) => Number(n ?? 0))
      : []
  };
}

async function extractApiError(res: Response, fallbackMsg: string): Promise<string> {
  const errJson = await res.json().catch(() => null);
  return errJson?.error?.message || errJson?.message || fallbackMsg;
}

function getAuthHeaders(isFormData = false): Record<string, string> {
  const token = getStoredToken();
  const headers: Record<string, string> = {
    'Accept': 'application/json'
  };
  if (!isFormData) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  return headers;
}

async function authenticatedFetch(url: string, init?: RequestInit): Promise<Response> {
  const isFormData = typeof FormData !== 'undefined' && init?.body instanceof FormData;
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
        'Authorization': `Bearer ${newToken}`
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

// -------------------------------------------------------------
// Exam Endpoints
// -------------------------------------------------------------

export async function fetchExams(params?: {
  status?: string;
  subjectId?: number;
  page?: number;
  size?: number;
}): Promise<ExamItem[]> {
  const searchParams = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') searchParams.append('status', params.status);
  if (params?.subjectId) searchParams.append('subjectId', params.subjectId.toString());
  searchParams.append('page', (params?.page ?? 0).toString());
  searchParams.append('size', (params?.size ?? 50).toString());

  const res = await authenticatedFetch(`${BASE_URL}/admin/exams?${searchParams.toString()}`);
  if (!res.ok) {
    const errJson = await res.json().catch(() => null);
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể tải danh sách đề thi (HTTP ${res.status})`);
  }
  const json = await res.json();
  const content = json.data?.content || json.data;
  if (!Array.isArray(content)) {
    return [];
  }
  return content.map((item: any) => ({
    id: item.id,
    examCode: item.examCode || `VSAT_${item.id}`,
    title: item.title,
    subjectId: item.subjectId || 1,
    subjectName: getSubjectNameById(item.subjectId || 1),
    questionCount: item.questionCount ?? 0,
    durationMinutes: item.durationMinutes || getExpectedVsatDuration(item.subjectId || 1),
    difficulty: item.difficulty || 'MEDIUM',
    pricingType: item.pricingType || 'FREE',
    price: item.price !== undefined && item.price !== null ? Number(item.price) : 0,
    status: item.status || 'DRAFT',
    tags: item.tags || 'vsat,2026',
    totalAttempts: item.totalAttempts || 0,
    avgScore: item.avgScore || 0,
    lockVersion: item.lockVersion ?? 0,
    updatedAt: item.updatedAt ? item.updatedAt.substring(0, 10) : ''
  }));
}

export async function fetchExamDetail(id: number): Promise<ExamDetail | null> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${id}`);
    if (res.ok) {
      const json = await res.json();
      const item = json.data;
      if (item) {
        return {
          id: item.id,
          examCode: item.examCode,
          title: item.title,
          subjectId: item.subjectId,
          subjectName: getSubjectNameById(item.subjectId || 1),
          description: item.description,
          questionCount: item.questionCount ?? 0,
          durationMinutes: item.durationMinutes,
          difficulty: item.difficulty,
          pricingType: item.pricingType || 'FREE',
          price: item.price !== undefined && item.price !== null ? Number(item.price) : 0,
          status: item.status,
          tags: item.tags,
          scoringProfileCode: item.scoringProfileCode || 'VSAT_2026_DRAFT_SPEC_150',
          lockVersion: item.lockVersion ?? 0,
          updatedAt: item.updatedAt ? item.updatedAt.substring(0, 10) : undefined
        };
      }
    }
  } catch (err) {
    console.warn(`fetchExamDetail(${id}) failed:`, err);
  }
  return null;
}

export async function createExam(exam: Partial<ExamDetail>): Promise<ExamDetail> {
  const resolvedPricingType = exam.pricingType || 'FREE';
  const resolvedPrice = resolvedPricingType === 'FREE' ? 0 : Math.max(0, Number(exam.price ?? 0));
  const payload = {
    examCode: exam.examCode || `VSAT_2026_${Date.now() % 100000}`,
    title: exam.title || 'Đề thi thử V-SAT 2026',
    subjectId: exam.subjectId || 1,
    description: exam.description || 'Đề thi chuẩn hóa V-SAT 2026',
    durationMinutes: exam.durationMinutes || getExpectedVsatDuration(exam.subjectId || 1, exam.subjectName, exam.examCode),
    difficulty: exam.difficulty || 'HARD',
    pricingType: resolvedPricingType,
    price: resolvedPrice,
    tags: exam.tags || 'vsat,2026',
    scoringProfileCode: exam.scoringProfileCode
  };

  const res = await authenticatedFetch(`${BASE_URL}/admin/exams`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    const errorJson = await res.json().catch(() => ({}));
    throw new Error(errorJson?.error?.message || errorJson?.message || `Không thể tạo đề thi (HTTP ${res.status})`);
  }
  const json = await res.json();
  const created = json.data;
  return {
    ...exam,
    id: created.id,
    examCode: created.examCode,
    title: created.title,
    pricingType: created.pricingType || resolvedPricingType,
    price: created.price !== undefined && created.price !== null ? Number(created.price) : resolvedPrice,
    status: created.status || 'DRAFT',
    questionCount: created.questionCount ?? 0,
    lockVersion: created.lockVersion ?? 0,
    scoringProfileCode: created.scoringProfileCode || exam.scoringProfileCode
  } as ExamDetail;
}

export async function updateExam(id: number, exam: Partial<ExamDetail>): Promise<ExamDetail | null> {
  const resolvedPricingType = exam.pricingType || 'FREE';
  const resolvedPrice = resolvedPricingType === 'FREE' ? 0 : Math.max(0, Number(exam.price ?? 0));
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${id}`, {
    method: 'PUT',
    body: JSON.stringify({
      title: exam.title,
      subjectId: exam.subjectId,
      description: exam.description,
      durationMinutes: exam.durationMinutes,
      difficulty: exam.difficulty,
      pricingType: resolvedPricingType,
      price: resolvedPrice,
      tags: exam.tags,
      scoringProfileCode: exam.scoringProfileCode,
      lockVersion: exam.lockVersion
    })
  });
  if (res.status === 409) {
    const errJson = await res.json().catch(() => ({}));
    const message = errJson?.error?.message || 'Xung đột chỉnh sửa đồng thời (CONCURRENT_MODIFICATION). Đề thi đã được người khác cập nhật trước đó, vui lòng tải lại trang.';
    throw new Error(message);
  }
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể cập nhật đề thi (HTTP ${res.status})`);
  }
  const json = await res.json().catch(() => null);
  const updated = json?.data;
  if (!updated) return null;
  return {
    ...exam,
    id: updated.id ?? id,
    examCode: updated.examCode ?? exam.examCode ?? `VSAT_${id}`,
    title: updated.title ?? exam.title ?? '',
    subjectId: updated.subjectId ?? exam.subjectId ?? 1,
    subjectName: getSubjectNameById(updated.subjectId ?? exam.subjectId ?? 1),
    questionCount: updated.questionCount ?? exam.questionCount ?? 0,
    durationMinutes: updated.durationMinutes ?? exam.durationMinutes ?? 90,
    difficulty: updated.difficulty ?? exam.difficulty ?? 'MEDIUM',
    pricingType: updated.pricingType || resolvedPricingType,
    price: updated.price !== undefined && updated.price !== null ? Number(updated.price) : resolvedPrice,
    status: updated.status ?? exam.status ?? 'DRAFT',
    lockVersion: updated.lockVersion ?? ((exam.lockVersion ?? 0) + 1),
    scoringProfileCode: updated.scoringProfileCode || exam.scoringProfileCode
  };
}

export async function discardDraftExam(id: number): Promise<void> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${id}`, {
    method: 'DELETE'
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể xóa bản nháp đề thi (HTTP ${res.status})`);
  }
}

export async function publishExam(id: number): Promise<boolean> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${id}/publish`, {
    method: 'POST'
  });
  if (!res.ok) {
    if (res.status === 403) {
      throw new Error('Chỉ Quản trị cấp cao mới được phát hành đề');
    }
    const errJson = await res.json().catch(() => ({}));
    const message = errJson?.error?.message || errJson?.message || `Lỗi phát hành đề thi (HTTP ${res.status})`;
    throw new Error(message);
  }
  return true;
}

export async function submitExamForReview(id: number): Promise<boolean> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${id}/submit-review`, {
    method: 'POST'
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    const message = errJson?.error?.message || errJson?.message || `Lỗi gửi duyệt đề thi (HTTP ${res.status})`;
    throw new Error(message);
  }
  return true;
}

// -------------------------------------------------------------
// Question Bank Endpoints
// -------------------------------------------------------------

export async function fetchBankQuestions(params?: {
  status?: string;
  subjectId?: number;
  questionType?: string;
  q?: string;
}): Promise<FullQuestionItem[]> {
  const currentUser = getStoredUser();
  const isCollaboratorOnly = currentUser?.role?.toUpperCase() === 'COLLABORATOR';

  const query = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') query.append('status', params.status);
  if (params?.subjectId) query.append('subjectId', params.subjectId.toString());
  if (params?.questionType && params.questionType !== 'ALL') query.append('questionType', params.questionType);
  if (params?.q) query.append('q', params.q);

  let res = await authenticatedFetch(
    isCollaboratorOnly
      ? `${BASE_URL}/collaborator/questions?${query.toString()}`
      : `${BASE_URL}/admin/questions/picker?${query.toString()}`
  );
  if (!res.ok && !isCollaboratorOnly && res.status === 403) {
    res = await authenticatedFetch(`${BASE_URL}/collaborator/questions?${query.toString()}`);
  }
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể tải ngân hàng câu hỏi (HTTP ${res.status})`);
  }
  const json = await res.json();
  const content = json.data?.content || json.data;
  if (!Array.isArray(content)) {
    return [];
  }
  return content.map((q: any) => ({
    id: q.id,
    questionCode: q.questionCode || `Q_${q.id}`,
    subjectId: q.subjectId || 1,
    subjectName: getSubjectNameById(q.subjectId || 1),
    topicId: q.topicId,
    topicName: q.topicName || 'Kiến thức cốt lõi',
    questionType: q.questionType || 'SINGLE_CHOICE',
    cognitiveLevel: q.cognitiveLevel || 'UNDERSTANDING',
    difficulty: q.difficulty || 'MEDIUM',
    questionText: q.questionTextSnippet || q.questionText || 'Nội dung câu hỏi...',
    imageUrl: q.imageUrl || undefined,
    status: q.status || 'APPROVED',
    rawPoints: 6.0,
    audioUrl: q.audioUrl || q.questionGroup?.audioUrl,
    updatedAt: q.updatedAt ? q.updatedAt.substring(0, 10) : ''
  }));
}

export async function submitQuestionForReview(id: number): Promise<ReviewActionResult> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/collaborator/questions/${id}/submit-for-review`, {
      method: 'POST'
    });
    if (res.ok) return { ok: true };
    const err = await res.json().catch(() => ({}));
    return { ok: false, error: err?.error?.message || err?.message || `Gửi duyệt thất bại (HTTP ${res.status})` };
  } catch (e: unknown) {
    return { ok: false, error: e instanceof Error ? e.message : 'Lỗi kết nối mạng' };
  }
}

export interface ReviewActionResult {
  ok: boolean;
  error?: string;
}

export async function fetchReviewQueue(params?: {
  status?: string;
  page?: number;
  size?: number;
}): Promise<FullQuestionItem[]> {
  const query = new URLSearchParams();
  if (params?.status && params.status !== "ALL") query.append("status", params.status);
  query.append("page", (params?.page ?? 0).toString());
  query.append("size", (params?.size ?? 50).toString());

  const res = await authenticatedFetch(BASE_URL + "/admin/questions?" + query.toString());
  if (!res.ok) {
    const errorJson = await res.json().catch(() => ({}));
    throw new Error(errorJson?.error?.message || errorJson?.message || ("Lỗi tải danh sách duyệt (" + res.status + ")"));
  }
  const json = await res.json();
  const content = json.data?.content || json.data;
  if (!Array.isArray(content)) return [];

  return content.map((q: any) => ({
    id: q.id,
    questionCode: q.questionCode || ("Q_" + q.id),
    subjectId: q.subjectId || 1,
    subjectName: getSubjectNameById(q.subjectId || 1),
    topicName: q.topicName || ("Chủ đề #" + (q.topicId || 1)),
    questionType: q.questionType || "SINGLE_CHOICE",
    cognitiveLevel: q.cognitiveLevel || "UNDERSTANDING",
    difficulty: q.difficulty || "MEDIUM",
    questionText: q.questionTextSnippet || q.questionText || "(Chưa có nội dung xem trước)",
    status: q.status || "PENDING_REVIEW",
    rawPoints: 6.0,
    audioUrl: q.audioUrl || q.questionGroup?.audioUrl,
    updatedAt: q.updatedAt ? q.updatedAt.substring(0, 10) : undefined
  }));
}

function normalizeFullQuestionItem(q: any, fallback?: Partial<FullQuestionItem>): FullQuestionItem {
  const rawOptions = Array.isArray(q?.options) ? q.options : [];
  const questionType = q?.questionType || fallback?.questionType || 'SINGLE_CHOICE';
  const subjectId = q?.subjectId ?? fallback?.subjectId ?? 1;

  let trueFalseItems = q?.trueFalseItems;
  let matchingPairs = q?.matchingPairs;
  let shortAnswerKey = q?.shortAnswerKey;

  if (questionType === 'TRUE_FALSE' && (!Array.isArray(trueFalseItems) || trueFalseItems.length === 0) && rawOptions.length > 0) {
    trueFalseItems = rawOptions.map((opt: any, idx: number) => ({
      key: (opt.optionLabel ?? opt.label ?? String.fromCharCode(97 + idx)).toLowerCase(),
      text: opt.optionText ?? opt.text ?? '',
      isCorrect: Boolean(opt.isCorrect)
    }));
  } else if (questionType === 'TRUE_FALSE' && (!Array.isArray(trueFalseItems) || trueFalseItems.length === 0) && fallback?.trueFalseItems) {
    trueFalseItems = fallback.trueFalseItems;
  }

  if (questionType === 'MATCHING' && (!Array.isArray(matchingPairs) || matchingPairs.length === 0) && rawOptions.length > 0) {
    matchingPairs = rawOptions.map((opt: any, idx: number) => {
      const textVal = String(opt.optionText ?? opt.text ?? '');
      const parts = textVal.split('⇄').map((s: string) => s.trim());
      return {
        left: parts[0] || opt.optionLabel || opt.label || `${idx + 1}. `,
        right: parts[1] || ''
      };
    });
  } else if (questionType === 'MATCHING' && (!Array.isArray(matchingPairs) || matchingPairs.length === 0) && fallback?.matchingPairs) {
    matchingPairs = fallback.matchingPairs;
  }

  if (questionType === 'SHORT_ANSWER' && !shortAnswerKey && rawOptions.length > 0) {
    shortAnswerKey = {
      acceptedAnswer: rawOptions[0].optionText ?? rawOptions[0].text ?? '',
      tolerance: 0,
      unit: ''
    };
  } else if (questionType === 'SHORT_ANSWER' && !shortAnswerKey && fallback?.shortAnswerKey) {
    shortAnswerKey = fallback.shortAnswerKey;
  }

  const audioUrl = q?.audioUrl || q?.questionGroup?.audioUrl || fallback?.audioUrl || undefined;
  const audioObjectKey = (q as any)?.audioObjectKey || q?.questionGroup?.audioObjectKey || fallback?.audioObjectKey || undefined;
  const maxPlays = q?.maxPlays || q?.questionGroup?.maxPlays || fallback?.maxPlays || 2;
  const lockVersion = q?.lockVersion !== undefined ? q.lockVersion : (fallback?.lockVersion ?? 1);

  const questionGroup = q?.questionGroup
    ? {
        ...q.questionGroup,
        audioUrl: audioUrl || q.questionGroup.audioUrl,
        audioObjectKey: audioObjectKey || q.questionGroup.audioObjectKey,
        audioProtected: Boolean(q.questionGroup.audioProtected || audioObjectKey),
        maxPlays
      }
    : ((audioUrl || audioObjectKey) ? {
        id: q?.questionGroupId || fallback?.questionGroupId || 0,
        audioUrl,
        audioObjectKey,
        audioProtected: Boolean(audioObjectKey),
        maxPlays
      } : fallback?.questionGroup);

  const normalizedOptions = rawOptions.length > 0
    ? rawOptions.map((opt: any, idx: number) => ({
        label: opt.optionLabel ?? opt.label ?? String.fromCharCode(65 + idx),
        text: opt.optionText ?? opt.text ?? '',
        isCorrect: Boolean(opt.isCorrect)
      }))
    : fallback?.options;

  return {
    ...fallback,
    id: q?.id ?? fallback?.id ?? 0,
    questionCode: q?.questionCode ?? fallback?.questionCode ?? `Q_${q?.id ?? 0}`,
    subjectId,
    subjectName: getSubjectNameById(subjectId),
    topicId: q?.topicId ?? fallback?.topicId,
    topicName: q?.topicName ?? fallback?.topicName,
    questionGroupId: q?.questionGroupId ?? fallback?.questionGroupId,
    questionGroup,
    questionType,
    cognitiveLevel: q?.cognitiveLevel || fallback?.cognitiveLevel || 'UNDERSTANDING',
    difficulty: q?.difficulty || fallback?.difficulty || 'MEDIUM',
    questionText: q?.questionText ?? fallback?.questionText ?? '',
    imageUrl: q?.imageUrl !== undefined ? (q.imageUrl || undefined) : fallback?.imageUrl,
    explanation: q?.explanation ?? fallback?.explanation ?? '',
    status: q?.status || fallback?.status || 'DRAFT',
    rawPoints: q?.rawPoints ?? fallback?.rawPoints ?? 6.0,
    lockVersion,
    audioUrl,
    audioObjectKey,
    maxPlays,
    updatedAt: q?.updatedAt ? String(q.updatedAt).substring(0, 10) : fallback?.updatedAt,
    options: normalizedOptions,
    trueFalseItems,
    matchingPairs,
    shortAnswerKey
  } as FullQuestionItem;
}

export async function fetchQuestionDetail(id: number): Promise<FullQuestionItem | null> {
  let res = await authenticatedFetch(BASE_URL + "/admin/questions/" + id);
  if (!res.ok) {
    res = await authenticatedFetch(BASE_URL + "/collaborator/questions/" + id);
  }
  if (!res.ok) {
    return null;
  }
  const json = await res.json();
  const q = json.data;
  if (!q) return null;

  return normalizeFullQuestionItem(q);
}

export async function approveBankQuestion(id: number, comment?: string): Promise<ReviewActionResult> {
  try {
    const res = await authenticatedFetch(BASE_URL + "/admin/questions/" + id + "/approve", {
      method: "POST",
      body: comment ? JSON.stringify({ comment }) : undefined
    });
    if (res.ok) return { ok: true };
    const err = await res.json().catch(() => ({}));
    return { ok: false, error: err?.error?.message || err?.message || ("Lỗi phê duyệt (" + res.status + ")") };
  } catch (e: any) {
    return { ok: false, error: e?.message || "Lỗi kết nối mạng" };
  }
}

export async function rejectBankQuestion(id: number, comment = "Không đạt tiêu chuẩn"): Promise<ReviewActionResult> {
  try {
    const res = await authenticatedFetch(BASE_URL + "/admin/questions/" + id + "/reject", {
      method: "POST",
      body: JSON.stringify({ comment })
    });
    if (res.ok) return { ok: true };
    const err = await res.json().catch(() => ({}));
    return { ok: false, error: err?.error?.message || err?.message || ("Lỗi từ chối (" + res.status + ")") };
  } catch (e: any) {
    return { ok: false, error: e?.message || "Lỗi kết nối mạng" };
  }
}

export async function requestRevisionBankQuestion(id: number, comment = "Cần chỉnh sửa nội dung"): Promise<ReviewActionResult> {
  try {
    const res = await authenticatedFetch(BASE_URL + "/admin/questions/" + id + "/request-revision", {
      method: "POST",
      body: JSON.stringify({ comment })
    });
    if (res.ok) return { ok: true };
    const err = await res.json().catch(() => ({}));
    return { ok: false, error: err?.error?.message || err?.message || ("Lỗi yêu cầu sửa (" + res.status + ")") };
  } catch (e: any) {
    return { ok: false, error: e?.message || "Lỗi kết nối mạng" };
  }
}
function buildOptionsForQuestion(q: Partial<FullQuestionItem>): any[] {
  const options: any[] = [];
  const type = q.questionType;

  if (type === 'SINGLE_CHOICE') {
    if (q.options && q.options.length > 0) {
      q.options.forEach((opt, idx) => {
        options.push({
          optionLabel: opt.label || String.fromCharCode(65 + idx),
          optionText: opt.text || '',
          isCorrect: Boolean(opt.isCorrect),
          displayOrder: idx + 1
        });
      });
    }
  } else if (type === 'TRUE_FALSE') {
    if (q.trueFalseItems && q.trueFalseItems.length > 0) {
      q.trueFalseItems.forEach((item: any, idx: number) => {
        const label = (item.key || String.fromCharCode(97 + idx)).toLowerCase();
        const text = item.statement ?? item.text ?? '';
        const isCorrect = Boolean(item.isTrue !== undefined ? item.isTrue : item.isCorrect);
        options.push({
          optionLabel: label,
          optionText: text,
          isCorrect,
          displayOrder: idx + 1
        });
      });
    }
  } else if (type === 'MATCHING') {
    if (q.matchingPairs && q.matchingPairs.length > 0) {
      q.matchingPairs.forEach((pair: any, idx: number) => {
        const left = pair.leftItem ?? pair.left ?? '';
        const right = pair.rightChoice ?? pair.right ?? '';
        options.push({
          optionLabel: String(idx + 1),
          optionText: `${left} ⇄ ${right}`,
          isCorrect: true,
          displayOrder: idx + 1
        });
      });
    }
  } else if (type === 'SHORT_ANSWER') {
    if (q.shortAnswerKey) {
      const ans = typeof q.shortAnswerKey === 'object' ? (q.shortAnswerKey.acceptedAnswer ?? '') : String(q.shortAnswerKey);
      if (ans) {
        options.push({
          optionLabel: 'A',
          optionText: String(ans),
          isCorrect: true,
          displayOrder: 1
        });
      }
    }
  } else if (q.options && q.options.length > 0) {
    q.options.forEach((opt, idx) => {
      options.push({
        optionLabel: opt.label || String.fromCharCode(65 + idx),
        optionText: opt.text || '',
        isCorrect: Boolean(opt.isCorrect),
        displayOrder: idx + 1
      });
    });
  }

  return options;
}

export async function createBankQuestion(q: Partial<FullQuestionItem>): Promise<FullQuestionItem> {
  const options = buildOptionsForQuestion(q);
  const audioObjectKey = q.audioObjectKey ?? q.questionGroup?.audioObjectKey;
  const audioUrl = audioObjectKey ? undefined : (q.audioUrl ?? q.questionGroup?.audioUrl);
  const audioDurationSec = (q as any).audioDurationSec || (q.questionGroup as any)?.audioDurationSec || undefined;
  const maxPlays = q.maxPlays || q.questionGroup?.maxPlays || undefined;

  const payload: any = {
    subjectId: q.subjectId || 1,
    topicId: q.topicId || 1,
    difficulty: q.difficulty || 'MEDIUM',
    questionType: q.questionType || 'SINGLE_CHOICE',
    cognitiveLevel: q.cognitiveLevel || 'UNDERSTANDING',
    questionText: q.questionText || '',
    imageUrl: q.imageUrl,
    explanation: q.explanation || '',
    options,
    questionGroup: q.questionGroup,
    audioUrl,
    audioObjectKey,
    audioDurationSec,
    maxPlays,
    lockVersion: q.lockVersion
  };

  const res = await authenticatedFetch(`${BASE_URL}/collaborator/questions`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (res.ok) {
    const json = await res.json();
    const created = json.data;
    return normalizeFullQuestionItem(created, {
      ...q,
      audioUrl: created?.audioUrl || created?.questionGroup?.audioUrl || audioUrl,
      audioObjectKey: created?.questionGroup?.audioObjectKey || audioObjectKey,
      maxPlays: created?.maxPlays || maxPlays
    });
  }
  const errJson = await res.json().catch(() => ({}));
  const message = errJson?.error?.message || errJson?.message || (
    res.status === 409
      ? 'Xung đột phiên bản (CONCURRENT_MODIFICATION).'
      : `Không thể tạo câu hỏi (HTTP ${res.status})`
  );
  const err: any = new Error(message);
  err.status = res.status;
  err.code = errJson?.error?.code || (res.status === 409 ? 'CONCURRENT_MODIFICATION' : undefined);
  throw err;
}

export async function updateBankQuestion(id: number, q: Partial<FullQuestionItem>): Promise<FullQuestionItem | null> {
  const options = buildOptionsForQuestion(q);
  const audioObjectKey = q.audioObjectKey ?? q.questionGroup?.audioObjectKey;
  const audioUrl = audioObjectKey ? undefined : (q.audioUrl ?? q.questionGroup?.audioUrl);
  const audioDurationSec = (q as any).audioDurationSec || (q.questionGroup as any)?.audioDurationSec || undefined;
  const maxPlays = q.maxPlays || q.questionGroup?.maxPlays || undefined;

  const payload: any = {
    subjectId: q.subjectId,
    topicId: q.topicId,
    difficulty: q.difficulty,
    questionType: q.questionType,
    cognitiveLevel: q.cognitiveLevel,
    questionText: q.questionText,
    imageUrl: q.imageUrl,
    explanation: q.explanation,
    options,
    questionGroup: q.questionGroup,
    audioUrl,
    audioObjectKey,
    audioDurationSec,
    maxPlays,
    lockVersion: q.lockVersion
  };

  let res = await authenticatedFetch(`${BASE_URL}/collaborator/questions/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload)
  });

  if (!res.ok && (res.status === 404 || res.status === 403)) {
    res = await authenticatedFetch(`${BASE_URL}/admin/questions/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload)
    });
  }

  if (res.status === 409) {
    const errJson = await res.json().catch(() => ({}));
    const message = errJson?.error?.message || errJson?.message || 'Xung đột chỉnh sửa đồng thời (CONCURRENT_MODIFICATION). Câu hỏi đã được thay đổi bởi phiên làm việc khác, vui lòng tải lại trang.';
    const err: any = new Error(message);
    err.status = 409;
    err.code = errJson?.error?.code || 'CONCURRENT_MODIFICATION';
    throw err;
  }

  if (res.ok) {
    const json = await res.json();
    if (!json?.data) return null;
    return normalizeFullQuestionItem(json.data, q);
  }

  const errJson = await res.json().catch(() => ({}));
  const message = errJson?.error?.message || errJson?.message || `Cập nhật câu hỏi thất bại (${res.status})`;
  const err: any = new Error(message);
  err.status = res.status;
  err.code = errJson?.error?.code;
  throw err;
}

// -------------------------------------------------------------
// Exam Questions Composition Endpoints
// -------------------------------------------------------------

export async function fetchExamQuestions(examId: number): Promise<ExamQuestionDetail[]> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${examId}/questions`);
    if (res.ok) {
      const json = await res.json();
      return json.data || [];
    }
  } catch (err) {
    console.warn(`fetchExamQuestions(${examId}) failed:`, err);
  }
  return [];
}

export async function addQuestionToExam(examId: number, questionId: number): Promise<boolean> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${examId}/questions`, {
    method: 'POST',
    body: JSON.stringify({ questionId })
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể thêm câu hỏi vào đề (HTTP ${res.status})`);
  }
  return true;
}

export async function removeQuestionFromExam(examId: number, questionId: number): Promise<boolean> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${examId}/questions/${questionId}`, {
    method: 'DELETE'
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể xóa câu hỏi khỏi đề (HTTP ${res.status})`);
  }
  return true;
}

export async function reorderExamQuestions(examId: number, questionIds: number[]): Promise<boolean> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${examId}/questions/reorder`, {
    method: 'PUT',
    body: JSON.stringify({ questionIds })
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể sắp xếp câu hỏi (HTTP ${res.status})`);
  }
  return true;
}

export async function fetchQuestionPicker(params?: {
  subjectId?: number;
  topicId?: number;
  questionType?: string;
  q?: string;
  page?: number;
  size?: number;
}): Promise<QuestionPickerItem[]> {
  const query = new URLSearchParams();
  if (params?.subjectId) query.append('subjectId', params.subjectId.toString());
  if (params?.topicId) query.append('topicId', params.topicId.toString());
  if (params?.questionType) query.append('questionType', params.questionType);
  if (params?.q) query.append('q', params.q);
  query.append('page', (params?.page ?? 0).toString());
  query.append('size', (params?.size ?? 50).toString());

  const res = await authenticatedFetch(`${BASE_URL}/admin/questions/picker?${query.toString()}`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải danh sách câu hỏi nguồn (HTTP ${res.status})`));
  }
  const json = await res.json();
  const content = json.data?.content || json.data;
  if (!Array.isArray(content)) {
    return [];
  }
  return content.map((q: any) => ({
    id: q.id,
    questionCode: q.questionCode || `Q_${q.id}`,
    questionTextSnippet: q.questionTextSnippet || 'Câu hỏi V-SAT...',
    subjectId: q.subjectId,
    topicId: q.topicId,
    topicName: q.topicName,
    questionType: q.questionType || 'SINGLE_CHOICE',
    difficulty: q.difficulty || 'MEDIUM',
    status: q.status || 'APPROVED',
    imageUrl: q.imageUrl
  }));
}

export async function fetchSubjectTopics(subjectId: number): Promise<SubjectTopicItem[]> {
  try {
    const res = await fetch(`${BASE_URL}/subjects/${subjectId}/topics`, {
      headers: { Accept: 'application/json' }
    });
    if (!res.ok) return [];
    const json = await res.json();
    const list = json?.data;
    if (!Array.isArray(list)) return [];
    return list.map((t: any) => ({
      id: Number(t.id),
      subjectId: Number(t.subjectId ?? subjectId),
      code: t.code,
      name: t.name || `Chủ đề #${t.id}`
    }));
  } catch {
    return [];
  }
}

export async function fetchBlueprints(subjectId?: number): Promise<BlueprintItem[]> {
  const url = subjectId ? `${BASE_URL}/admin/blueprints?subjectId=${subjectId}` : `${BASE_URL}/admin/blueprints`;
  const res = await authenticatedFetch(url);
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể tải danh sách ma trận (HTTP ${res.status})`);
  }
  const json = await res.json();
  return Array.isArray(json.data) ? json.data : [];
}

export async function createBlueprint(payload: Partial<BlueprintItem>): Promise<BlueprintItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/blueprints`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Tạo ma trận thất bại (HTTP ${res.status})`);
  }
  const json = await res.json();
  return json.data;
}

export async function updateBlueprint(id: number, payload: Partial<BlueprintItem>): Promise<BlueprintItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/blueprints/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Cập nhật ma trận thất bại (HTTP ${res.status})`);
  }
  const json = await res.json();
  return json.data;
}

export async function deleteBlueprint(id: number): Promise<boolean> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/blueprints/${id}`, {
    method: 'DELETE'
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    const message = errJson?.error?.message || errJson?.message || `Không thể xóa ma trận (HTTP ${res.status})`;
    throw new Error(message);
  }
  return true;
}

export async function generateByMatrix(examId: number, blueprintId = 1, variantCount = 4, maxExposureRate = 0.3): Promise<any> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${examId}/generate-by-matrix`, {
    method: 'POST',
    body: JSON.stringify({ blueprintId, variantCount, maxExposureRate })
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể sinh đề theo ma trận (HTTP ${res.status})`);
  }
  const json = await res.json();
  return json.data;
}

export async function fetchExamVariants(examId: number): Promise<ExamVariantItem[]> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${examId}/variants`);
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể tải mã đề hoán vị (HTTP ${res.status})`);
  }
  const json = await res.json();
  return Array.isArray(json.data) ? json.data : [];
}

export async function generateExamVariants(
  examId: number,
  config?: {
    variantCount?: number;
    shuffleQuestions?: boolean;
    shuffleMcq?: boolean;
    shuffleMatching?: boolean;
    randomSeed?: string;
  }
): Promise<ExamVariantItem[]> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${examId}/variants/generate`, {
    method: 'POST',
    body: JSON.stringify(config || { variantCount: 4 })
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể sinh mã đề hoán vị (HTTP ${res.status})`);
  }
  const json = await res.json();
  return Array.isArray(json.data) ? json.data : [];
}

export async function fetchSubjects(): Promise<Array<{ id: number; code: string; name: string }>> {
  try {
    const res = await fetch(`${BASE_URL}/subjects`);
    if (res.ok) {
      const json = await res.json();
      if (Array.isArray(json.data) && json.data.length > 0) {
        return json.data;
      }
    }
  } catch {
    // fallback
  }
  return [
    { id: 1, code: 'MATH', name: 'Toán học' },
    { id: 2, code: 'ENG', name: 'Tiếng Anh' },
    { id: 3, code: 'PHY', name: 'Vật lí' },
    { id: 4, code: 'CHEM', name: 'Hóa học' },
    { id: 5, code: 'BIO', name: 'Sinh học' },
    { id: 6, code: 'HIS', name: 'Lịch sử' },
    { id: 7, code: 'GEO', name: 'Địa lí' },
    { id: 8, code: 'LIT', name: 'Ngữ văn' }
  ];
}

export async function fetchScoringProfiles(): Promise<ScoringProfileItem[]> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/scoring-profiles`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải danh sách barem chấm điểm (HTTP ${res.status})`));
  }
  const json = await res.json();
  return Array.isArray(json.data) ? json.data : [];
}

export interface MediaUploadResult {
  objectKey: string;
  url?: string | null;
  previewUrl?: string | null;
  visibility: 'PUBLIC' | 'PRIVATE';
  category: 'QUESTION_IMAGE' | 'EXAM_AUDIO' | 'AVATAR';
  contentType: string;
  sizeBytes: number;
  expiresInSeconds?: number;
}

export async function uploadAvatarFile(file: File): Promise<MediaUploadResult> {
  const formData = new FormData();
  formData.append('file', file);

  const res = await authenticatedFetch(`${BASE_URL}/media/avatar`, {
    method: 'POST',
    body: formData
  });

  if (res.ok) {
    const json = await res.json();
    return json.data as MediaUploadResult;
  }

  if (res.status === 404) {
    return uploadMediaFile(file, 'AVATAR');
  }

  const errJson = await res.json().catch(() => ({}));
  throw new Error(errJson?.error?.message || errJson?.message || `Tải ảnh đại diện thất bại (HTTP ${res.status})`);
}

export async function uploadMediaFile(
  file: File,
  category: 'QUESTION_IMAGE' | 'EXAM_AUDIO' | 'AVATAR' = 'QUESTION_IMAGE'
): Promise<MediaUploadResult> {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('category', category);

  let res = await authenticatedFetch(`${BASE_URL}/collaborator/media/upload`, {
    method: 'POST',
    body: formData
  });

  if (!res.ok && (res.status === 403 || res.status === 404)) {
    res = await authenticatedFetch(`${BASE_URL}/admin/media/upload`, {
      method: 'POST',
      body: formData
    });
  }

  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    const message = errJson?.error?.message || errJson?.message || `Tải tệp media thất bại (HTTP ${res.status})`;
    throw new Error(message);
  }

  const json = await res.json();
  return json.data as MediaUploadResult;
}

export async function uploadQuestionFile(
  file: File,
  dryRun = true
): Promise<QuestionImportResult> {
  const formData = new FormData();
  formData.append('file', file);

  const res = await authenticatedFetch(`${BASE_URL}/admin/questions/import?dryRun=${dryRun}`, {
    method: 'POST',
    body: formData
  });

  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    const message = errJson?.error?.message || errJson?.message || `Import file thất bại (HTTP ${res.status})`;
    throw new Error(message);
  }

  const json = await res.json();
  return json.data;
}

export async function downloadImportTemplate(): Promise<Blob> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/questions/import/template`, {
    method: 'GET'
  });

  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải tệp mẫu import (HTTP ${res.status})`));
  }

  return await res.blob();
}

export function triggerBlobDownload(blob: Blob, filename = 'vsat_question_import_template.xlsx') {
  const url = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.URL.revokeObjectURL(url);
}

export async function fetchSchedules(status?: string, examId?: number): Promise<ExamScheduleItem[]> {
  const params = new URLSearchParams();
  if (status && status !== "ALL") params.set("status", status);
  if (examId) params.set("examId", String(examId));
  const qs = params.toString() ? "?" + params.toString() : "";
  const res = await authenticatedFetch(BASE_URL + "/admin/exam-windows" + qs);
  if (!res.ok) {
    const errJson = await res.json().catch(() => null);
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể tải danh sách ca thi (HTTP ${res.status})`);
  }
  const json = await res.json();
  if (json?.data && Array.isArray(json.data)) {
    return json.data;
  }
  return [];
}

export async function createSchedule(data: {
  examId: number;
  windowCode: string;
  title?: string;
  mode: import("../types/exam").DeliveryMode;
  startAt?: string;
  endAt?: string;
  gracePeriodMinutes?: number;
  maxAttempts?: number;
  resultPolicy?: import("../types/exam").ResultReleasePolicy;
  hardStopAtEnd?: boolean;
  allowOffline?: boolean;
}): Promise<ExamScheduleItem> {
  const res = await authenticatedFetch(BASE_URL + "/admin/exam-windows", {
    method: "POST",
    body: JSON.stringify(data)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Lỗi tạo ca thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  return json.data;
}

export async function updateSchedule(id: number, data: Partial<ExamScheduleItem>): Promise<ExamScheduleItem> {
  const res = await authenticatedFetch(BASE_URL + "/admin/exam-windows/" + id, {
    method: "PUT",
    body: JSON.stringify(data)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Lỗi cập nhật ca thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  return json.data;
}

export async function updateScheduleStatus(id: number, status: "UPCOMING" | "RUNNING" | "CLOSED"): Promise<ExamScheduleItem> {
  const res = await authenticatedFetch(BASE_URL + "/admin/exam-windows/" + id + "/status?status=" + status, {
    method: "PATCH"
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Lỗi đổi trạng thái ca thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  return json.data;
}

export async function releaseScheduleResults(id: number, released: boolean): Promise<ExamScheduleItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exam-windows/${id}/release-results?released=${released}`, {
    method: 'PATCH'
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Lỗi cập nhật công bố kết quả (HTTP ${res.status})`));
  }
  const json = await res.json();
  return json.data;
}

export async function deleteSchedule(id: number): Promise<void> {
  const res = await authenticatedFetch(BASE_URL + "/admin/exam-windows/" + id, {
    method: "DELETE"
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Lỗi xóa ca thi (HTTP ${res.status})`));
  }
}

// -------------------------------------------------------------
// Admin Exam Sessions Monitoring & Export
// -------------------------------------------------------------

export interface AdminSessionPageResult {
  content: import("../types/exam").AdminSessionSummary[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export async function fetchAdminSessions(params: {
  examWindowId?: number;
  examId?: number;
  status?: string;
  minViolations?: number;
  q?: string;
  page?: number;
  size?: number;
}): Promise<AdminSessionPageResult> {
  const qs = new URLSearchParams();
  if (params.examWindowId) qs.set('examWindowId', String(params.examWindowId));
  if (params.examId) qs.set('examId', String(params.examId));
  if (params.status && params.status !== 'ALL') qs.set('status', params.status);
  if (params.minViolations && params.minViolations > 0) qs.set('minViolations', String(params.minViolations));
  if (params.q && params.q.trim()) qs.set('q', params.q.trim());
  qs.set('page', String(params.page ?? 0));
  qs.set('size', String(params.size ?? 20));

  const res = await authenticatedFetch(`${BASE_URL}/admin/sessions?${qs.toString()}`);
  if (!res.ok) {
    const errJson = await res.json().catch(() => null);
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể tải danh sách phiên thi (HTTP ${res.status})`);
  }
  const json = await res.json();
  const data = json?.data;
  return {
    content: Array.isArray(data?.content) ? data.content : [],
    totalElements: Number(data?.totalElements ?? 0),
    totalPages: Number(data?.totalPages ?? 0),
    number: Number(data?.number ?? 0),
    size: Number(data?.size ?? (params.size ?? 20))
  };
}

export async function fetchAdminSessionDetail(id: number): Promise<import("../types/exam").AdminSessionDetail> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/sessions/${id}`);
  if (!res.ok) {
    const errJson = await res.json().catch(() => null);
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể tải chi tiết phiên thi (HTTP ${res.status})`);
  }
  const json = await res.json();
  return json.data;
}

export async function exportAdminSessions(params: {
  format: 'xlsx' | 'csv';
  examWindowId?: number;
  examId?: number;
  status?: string;
}): Promise<void> {
  const qs = new URLSearchParams();
  qs.set('format', params.format);
  if (params.examWindowId) qs.set('examWindowId', String(params.examWindowId));
  if (params.examId) qs.set('examId', String(params.examId));
  if (params.status && params.status !== 'ALL') qs.set('status', params.status);

  const res = await authenticatedFetch(`${BASE_URL}/admin/sessions/export?${qs.toString()}`);
  if (!res.ok) {
    const errJson = await res.json().catch(() => null);
    throw new Error(errJson?.error?.message || errJson?.message || `Xuất bảng điểm thất bại (HTTP ${res.status})`);
  }
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `vsat_sessions_export.${params.format}`;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

// -------------------------------------------------------------
// User Management Endpoints (Super Admin)
// -------------------------------------------------------------

export type UserRole = 'STUDENT' | 'COLLABORATOR' | 'CONTENT_ADMIN' | 'SUPER_ADMIN';
export type UserStatus = 'ACTIVE' | 'LOCKED' | 'SUSPENDED' | 'DEACTIVATED';

export interface UserSummaryItem {
  id: number;
  full_name: string;
  email: string;
  phone: string | null;
  role: UserRole;
  status: UserStatus;
  avatar_url: string | null;
  created_at: string;
  last_login_at: string | null;
}

export interface UserPageResult {
  content: UserSummaryItem[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
}

export async function fetchUsers(params?: {
  role?: string;
  status?: string;
  keyword?: string;
  page?: number;
  size?: number;
}): Promise<UserPageResult> {
  const query = new URLSearchParams();
  if (params?.role && params.role !== 'ALL') query.append('role', params.role);
  if (params?.status && params.status !== 'ALL') query.append('status', params.status);
  if (params?.keyword && params.keyword.trim()) query.append('keyword', params.keyword.trim());
  query.append('page', (params?.page ?? 0).toString());
  query.append('size', (params?.size ?? 50).toString());

  const res = await authenticatedFetch(`${BASE_URL}/admin/users?${query.toString()}`);
  if (res.ok) {
    const json = await res.json();
    const pageData = json.data;
    if (pageData && Array.isArray(pageData.content)) {
      return {
        content: pageData.content,
        totalElements: pageData.totalElements ?? pageData.content.length,
        totalPages: pageData.totalPages ?? 1,
        page: pageData.number ?? (params?.page ?? 0),
        size: pageData.size ?? (params?.size ?? 50)
      };
    }
    return { content: [], totalElements: 0, totalPages: 0, page: 0, size: params?.size ?? 50 };
  }
  if (res.status === 403) {
    throw new Error('Không có quyền truy cập: Tài khoản hiện tại cần quyền Quản trị cấp cao');
  }
  const err = await res.json().catch(() => ({}));
  throw new Error(err?.error?.message || err?.message || `Lỗi tải danh sách người dùng (${res.status})`);
}

export async function lockUser(id: number): Promise<{ ok: boolean; message?: string }> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/users/${id}/lock`, {
      method: 'PATCH'
    });
    if (res.ok) {
      const json = await res.json().catch(() => null);
      return { ok: true, message: json?.message || 'Đã khoá tài khoản' };
    }
    const err = await res.json().catch(() => ({}));
    const msg = err?.error?.message || err?.message || (res.status === 403 ? 'Chỉ Quản trị cấp cao mới có quyền khóa tài khoản' : `Khóa tài khoản thất bại (${res.status})`);
    return { ok: false, message: msg };
  } catch (e: any) {
    return { ok: false, message: e?.message || 'Lỗi kết nối máy chủ' };
  }
}

export async function unlockUser(id: number): Promise<{ ok: boolean; message?: string }> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/users/${id}/unlock`, {
      method: 'PATCH'
    });
    if (res.ok) {
      const json = await res.json().catch(() => null);
      return { ok: true, message: json?.message || 'Đã mở khoá tài khoản' };
    }
    const err = await res.json().catch(() => ({}));
    const msg = err?.error?.message || err?.message || (res.status === 403 ? 'Chỉ Quản trị cấp cao mới có quyền mở khóa tài khoản' : `Mở khóa thất bại (${res.status})`);
    return { ok: false, message: msg };
  } catch (e: any) {
    return { ok: false, message: e?.message || 'Lỗi kết nối máy chủ' };
  }
}

export async function updateUserRole(id: number, role: UserRole): Promise<{ ok: boolean; data?: UserSummaryItem; message?: string }> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/users/${id}/role`, {
      method: 'PATCH',
      body: JSON.stringify({ role })
    });
    if (res.ok) {
      const json = await res.json();
      return { ok: true, data: json?.data, message: 'Cập nhật vai trò thành công' };
    }
    const err = await res.json().catch(() => ({}));
    const msg = err?.error?.message || err?.message || (
      res.status === 403
        ? 'Chỉ Quản trị cấp cao mới có quyền thay đổi vai trò người dùng'
        : res.status === 409
        ? 'Xung đột: Không thể hạ quyền Quản trị cấp cao cuối cùng'
        : `Cập nhật vai trò thất bại (${res.status})`
    );
    return { ok: false, message: msg };
  } catch (e: any) {
    return { ok: false, message: e?.message || 'Lỗi kết nối máy chủ' };
  }
}

// -------------------------------------------------------------
// Ticket Management Endpoints (Content & Super Admin)
// -------------------------------------------------------------

export type TicketStatus = 'OPEN' | 'IN_PROGRESS' | 'CLOSED';

export interface TicketItem {
  id: number;
  questionId: number | null;
  reporterUserId: number;
  message: string;
  status: TicketStatus;
  resolverNote: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TicketPageResult {
  content: TicketItem[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
}

export async function fetchTickets(params?: {
  status?: string;
  page?: number;
  size?: number;
}): Promise<TicketPageResult> {
  const query = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') query.append('status', params.status);
  query.append('page', (params?.page ?? 0).toString());
  query.append('size', (params?.size ?? 50).toString());

  const res = await authenticatedFetch(`${BASE_URL}/admin/tickets?${query.toString()}`);
  if (res.ok) {
    const json = await res.json();
    const pageData = json.data;
    if (pageData && Array.isArray(pageData.content)) {
      return {
        content: pageData.content,
        totalElements: pageData.totalElements ?? pageData.content.length,
        totalPages: pageData.totalPages ?? 1,
        page: pageData.number ?? (params?.page ?? 0),
        size: pageData.size ?? (params?.size ?? 50)
      };
    }
    return { content: [], totalElements: 0, totalPages: 0, page: 0, size: params?.size ?? 50 };
  }
  const err = await res.json().catch(() => ({}));
  throw new Error(err?.error?.message || err?.message || `Lỗi tải danh sách ticket (${res.status})`);
}

export async function updateTicket(
  id: number,
  payload: { status: TicketStatus; resolverNote?: string }
): Promise<{ ok: boolean; data?: TicketItem; message?: string }> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/tickets/${id}`, {
      method: 'PATCH',
      body: JSON.stringify(payload)
    });
    if (res.ok) {
      const json = await res.json();
      return { ok: true, data: json?.data, message: 'Cập nhật ticket thành công' };
    }
    const err = await res.json().catch(() => ({}));
    const msg = err?.error?.message || err?.message || `Cập nhật ticket thất bại (${res.status})`;
    return { ok: false, message: msg };
  } catch (e: unknown) {
    const errorMsg = e instanceof Error ? e.message : 'Lỗi kết nối máy chủ';
    return { ok: false, message: errorMsg };
  }
}

// -------------------------------------------------------------
// Phân hệ Thi Trực Tuyến Web - Web Student CBT (TASK-P1)
// -------------------------------------------------------------

const LOCAL_CBT_ANSWERS_PREFIX = 'vsat_cbt_answers_';

export async function fetchPublicExams(page = 0, size = 20): Promise<{ content: PublicExamSummary[]; totalElements: number }> {
  const hasToken = Boolean(getStoredToken());
  const res = hasToken
    ? await authenticatedFetch(`${BASE_URL}/exams?page=${page}&size=${size}`)
    : await safeFetch(`${BASE_URL}/exams?page=${page}&size=${size}`, {
        headers: { 'Accept': 'application/json' }
      });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải danh sách đề thi (${res.status})`));
  }
  const json = await res.json();
  const pageData = json?.data;
  if (pageData && Array.isArray(pageData.content)) {
    const mapped = pageData.content.map((item: any) => ({
      id: item.id,
      examCode: item.examCode || `VSAT_EXAM_${item.id}`,
      title: item.title || 'Đề thi V-SAT 2026',
      subjectId: item.subjectId || 1,
      subjectName: item.subjectName || getSubjectNameById(item.subjectId || 1),
      questionCount: item.questionCount ?? 25,
      durationMinutes: item.durationMinutes || getExpectedVsatDuration(item.subjectId || 1),
      difficulty: item.difficulty || 'MEDIUM',
      totalAttempts: item.totalAttempts || 0,
      avgScore: item.avgScore,
      description: item.description,
      pricingType: item.pricingType || 'FREE',
      price: item.price !== undefined && item.price !== null ? Number(item.price) : 0,
      hasAccess: item.hasAccess !== undefined ? Boolean(item.hasAccess) : (item.pricingType || 'FREE') === 'FREE'
    }));
    return {
      content: mapped,
      totalElements: pageData.totalElements ?? mapped.length
    };
  }
  return { content: [], totalElements: 0 };
}

export async function fetchPublicExamDetail(examId: number): Promise<PublicExamSummary | null> {
  const hasToken = Boolean(getStoredToken());
  const res = hasToken
    ? await authenticatedFetch(`${BASE_URL}/exams/${examId}`)
    : await safeFetch(`${BASE_URL}/exams/${examId}`, {
        headers: { 'Accept': 'application/json' }
      });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải chi tiết đề thi (${res.status})`));
  }
  const json = await res.json();
  const item = json?.data;
  if (!item) return null;
  return {
    id: item.id,
    examCode: item.examCode,
    title: item.title,
    subjectId: item.subjectId,
    subjectName: item.subjectName || getSubjectNameById(item.subjectId || 1),
    questionCount: item.questionCount,
    durationMinutes: item.durationMinutes,
    difficulty: item.difficulty,
    totalAttempts: item.totalAttempts,
    avgScore: item.avgScore,
    description: item.description,
    pricingType: item.pricingType || 'FREE',
    price: item.price !== undefined && item.price !== null ? Number(item.price) : 0,
    hasAccess: item.hasAccess !== undefined ? Boolean(item.hasAccess) : (item.pricingType || 'FREE') === 'FREE'
  };
}

export async function fetchPublicExamWindows(): Promise<PublicExamWindow[]> {
  const res = await safeFetch(`${BASE_URL}/exam-windows`, { headers: { 'Accept': 'application/json' } });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải danh sách ca thi (${res.status})`));
  }
  const json = await res.json();
  const list = json?.data;
  if (!Array.isArray(list)) return [];
  return list.map((w: any) => ({
    id: w.id,
    windowCode: w.windowCode || `WINDOW_${w.id}`,
    name: w.title || w.name || w.windowCode || 'Ca thi V-SAT',
    examId: w.examId || 1,
    examCode: w.examCode || 'VSAT_2026',
    examTitle: w.examTitle || 'Đề thi V-SAT',
    subjectName: w.subjectName || 'V-SAT',
    mode: w.mode || 'SCHEDULED_MOCK',
    startAt: w.startAt,
    endAt: w.endAt,
    status: w.status || 'RUNNING',
    activeCandidates: w.activeCandidates || 0
  }));
}

export async function startStudentSession(payload: StartSessionPayload): Promise<StudentSessionInfo> {
  const apiMode = payload.mode === 'SCHEDULED_MOCK' ? 'MOCK_EXAM' : payload.mode;
  const res = await authenticatedFetch(`${BASE_URL}/sessions/start`, {
    method: 'POST',
    body: JSON.stringify({
      ...payload,
      mode: apiMode
    })
  });

  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể khởi tạo phiên thi (HTTP ${res.status}).`));
  }

  const json = await res.json();
  const info = json?.data;
  if (!info) {
    throw new Error('Phản hồi khởi tạo phiên thi từ máy chủ không hợp lệ.');
  }

  return {
    id: info.id,
    examId: info.examId ?? payload.examId,
    mode: info.mode ?? apiMode,
    status: info.status || 'IN_PROGRESS',
    score: info.score,
    scorePercentage: info.scorePercentage,
    rawScore: info.rawScore,
    maxRawScore: info.maxRawScore,
    correctCount: info.correctCount,
    totalQuestions: info.totalQuestions ?? (info.orderedQuestionIds?.length || 0),
    timeSpentSeconds: info.timeSpentSeconds || 0,
    startedAt: info.startedAt || new Date().toISOString(),
    deadlineAt: info.deadlineAt ?? null,
    orderedQuestionIds: info.orderedQuestionIds || [],
    scoreReleased: info.scoreReleased,
    answersReleased: info.answersReleased,
    resultPolicy: info.resultPolicy,
    resultAvailableAt: info.resultAvailableAt,
    variantId: info.variantId,
    variantCode: info.variantCode,
    proctoringEnabled: payload.mode === 'SCHEDULED_MOCK'
  };
}

export async function fetchSessionQuestion(sessionId: number, questionId: number): Promise<StudentQuestionContent | null> {
  const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/questions/${questionId}`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải câu hỏi #${questionId} (HTTP ${res.status})`));
  }
  const json = await res.json();
  const q = json?.data;
  if (!q) {
    return null;
  }
  const questionType = q.questionType || 'SINGLE_CHOICE';
  const mappedOptions = Array.isArray(q.options)
    ? q.options.map((opt: any, idx: number) => {
        let defaultLabel = '';
        if (questionType === 'MATCHING') {
          defaultLabel = String(idx + 1);
        } else if (questionType === 'TRUE_FALSE') {
          defaultLabel = String.fromCharCode(97 + idx);
        } else {
          defaultLabel = String.fromCharCode(65 + idx);
        }
        const rawText = opt.optionText ?? opt.content ?? '';
        const optionText = (questionType === 'MATCHING' && rawText.includes('⇄'))
          ? rawText.split('⇄')[0].trim()
          : rawText;
        return {
          id: opt.id ?? idx + 1,
          optionLabel: opt.optionLabel || defaultLabel,
          optionText,
          imageUrl: opt.imageUrl || null
        };
      })
    : undefined;

  const derivedTrueFalseItems =
    questionType === 'TRUE_FALSE' && (!Array.isArray(q.trueFalseItems) || q.trueFalseItems.length === 0) && mappedOptions?.length
      ? mappedOptions.map((opt: { optionLabel?: string; optionText: string }, idx: number) => ({
          key: (opt.optionLabel || String.fromCharCode(97 + idx)).toLowerCase(),
          text: opt.optionText
        }))
      : q.trueFalseItems;

  return {
    id: q.id,
    questionCode: q.questionCode || `Q_${q.id}`,
    questionGroupId: q.questionGroupId,
    questionGroup: q.questionGroup,
    content: q.content || '',
    imageUrl: q.imageUrl || null,
    questionType,
    difficulty: q.difficulty,
    order: q.order,
    partNumber: q.partNumber,
    audioUrl: q.audioUrl || q.questionGroup?.audioUrl || null,
    audioDurationSec: q.audioDurationSec || q.questionGroup?.audioDurationSec || null,
    maxPlays: q.maxPlays || q.questionGroup?.maxPlays || 2,
    trueFalseItems: derivedTrueFalseItems,
    matchingChoices: Array.isArray(q.matchingChoices) ? q.matchingChoices : undefined,
    options: mappedOptions
  };
}

export async function saveSessionAnswer(
  sessionId: number,
  payload: SaveSessionAnswerPayload
): Promise<SaveAnswerResult> {
  // Luôn lưu câu trả lời của thí sinh vào localStorage để chống mất dữ liệu cục bộ
  try {
    const key = `${LOCAL_CBT_ANSWERS_PREFIX}${sessionId}`;
    const raw = localStorage.getItem(key);
    const existing: Record<number, SaveSessionAnswerPayload> = raw ? JSON.parse(raw) : {};
    existing[payload.questionId] = payload;
    localStorage.setItem(key, JSON.stringify(existing));
  } catch (err) {
    console.warn(`[saveSessionAnswer(${sessionId})] local storage write failed:`, err);
  }

  try {
    const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/answers`, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
    if (res.ok) {
      return { ok: true };
    }
    const errMsg = await extractApiError(res, `Không thể đồng bộ đáp án lên máy chủ (HTTP ${res.status})`);
    return { ok: false, error: errMsg };
  } catch (err: unknown) {
    console.warn(`[saveSessionAnswer(${sessionId})] API failed, kept local state:`, err);
    return {
      ok: false,
      error: formatFriendlyNetworkError(err, 'Mất kết nối máy chủ — đáp án đang được lưu cục bộ.')
    };
  }
}

export function getLocalSessionAnswers(sessionId: number): Record<number, SubmitAnswerPayload> {
  try {
    const key = `${LOCAL_CBT_ANSWERS_PREFIX}${sessionId}`;
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : {};
  } catch {
    return {};
  }
}

export async function fetchSessionAnswers(sessionId: number): Promise<Record<number, SubmitAnswerPayload>> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/answers`);
    if (res.ok) {
      const json = await res.json();
      const list = json?.data;
      if (Array.isArray(list)) {
        const map: Record<number, SubmitAnswerPayload> = {};
        for (const item of list) {
          const qId = item.questionId ?? item.id;
          if (qId) {
            map[qId] = {
              questionId: qId,
              selectedOptionId: item.selectedOptionId,
              answerPayload: item.answerPayload,
              bookmarked: Boolean(item.bookmarked),
              timeSpentSeconds: item.timeSpentSeconds
            };
          }
        }
        try {
          const key = `${LOCAL_CBT_ANSWERS_PREFIX}${sessionId}`;
          localStorage.setItem(key, JSON.stringify(map));
        } catch {}
        return map;
      }
    }
  } catch (err) {
    console.warn(`[fetchSessionAnswers(${sessionId})] failed, using local:`, err);
  }
  return getLocalSessionAnswers(sessionId);
}

export async function fetchSessionAudioPlays(sessionId: number): Promise<Record<string, number>> {
  const storageKey = `vsat_audio_plays_${sessionId}`;
  try {
    const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/audio-plays`);
    if (res.ok) {
      const json = await res.json();
      const data = json?.data;
      if (data && typeof data === 'object' && !Array.isArray(data)) {
        try {
          sessionStorage.setItem(storageKey, JSON.stringify(data));
        } catch {}
        return data as Record<string, number>;
      }
    }
  } catch (err) {
    console.warn(`[fetchSessionAudioPlays(${sessionId})] failed:`, err);
  }
  try {
    const raw = sessionStorage.getItem(storageKey);
    return raw ? JSON.parse(raw) : {};
  } catch {
    return {};
  }
}

export async function recordSessionAudioPlay(
  sessionId: number,
  audioKey: string
): Promise<SessionAudioPlayResponse> {
  const storageKey = `vsat_audio_plays_${sessionId}`;
  const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/audio-plays`, {
    method: 'POST',
    body: JSON.stringify({ audioKey })
  });

  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    const defaultMsg = res.status === 409
      ? 'Đã hết lượt nghe cho phép (409 Conflict)'
      : `Không thể ghi nhận lượt nghe audio (HTTP ${res.status})`;
    const err: any = new Error(errJson?.error?.message || errJson?.message || defaultMsg);
    err.status = res.status;
    throw err;
  }

  const json = await res.json();
  const result = json?.data as SessionAudioPlayResponse | undefined;
  if (!result) {
    throw new Error('Phản hồi audio không hợp lệ từ server');
  }

  try {
    const raw = sessionStorage.getItem(storageKey);
    const existing = raw ? JSON.parse(raw) : {};
    existing[result.audioKey || audioKey] = result.playCount;
    sessionStorage.setItem(storageKey, JSON.stringify(existing));
  } catch {}
  return result;
}

export async function submitStudentSession(sessionId: number): Promise<StudentSessionInfo> {
  const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/submit`, {
    method: 'POST'
  });
  if (!res.ok) {
    const errJson = await res.json().catch(() => null);
    throw new Error(errJson?.error?.message || errJson?.message || `Nộp bài thi thất bại (HTTP ${res.status})`);
  }
  const json = await res.json();
  const info = json?.data;
  if (!info) {
    throw new Error('Phản hồi nộp bài không hợp lệ từ máy chủ');
  }
  return {
    id: info.id,
    examId: info.examId || 1,
    mode: info.mode || 'MOCK_EXAM',
    status: 'SUBMITTED',
    score: info.score,
    scorePercentage: info.scorePercentage,
    rawScore: info.rawScore,
    maxRawScore: info.maxRawScore,
    correctCount: info.correctCount,
    totalQuestions: info.totalQuestions ?? 0,
    timeSpentSeconds: info.timeSpentSeconds ?? 0,
    startedAt: info.startedAt,
    submittedAt: info.submittedAt || new Date().toISOString(),
    orderedQuestionIds: info.orderedQuestionIds || [],
    scoreReleased: info.scoreReleased,
    answersReleased: info.answersReleased,
    resultPolicy: info.resultPolicy,
    resultAvailableAt: info.resultAvailableAt,
    variantId: info.variantId,
    variantCode: info.variantCode
  };
}

export async function fetchStudentSession(sessionId: number): Promise<StudentSessionInfo> {
  const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}`);
  if (!res.ok) {
    const errJson = await res.json().catch(() => null);
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể tải kết quả phiên thi (${res.status})`);
  }
  const json = await res.json();
  const info = json?.data;
  if (!info) {
    throw new Error('Phản hồi phiên thi không hợp lệ');
  }
  return {
    id: info.id,
    examId: info.examId ?? 1,
    mode: info.mode || 'MOCK_EXAM',
    status: info.status || 'SUBMITTED',
    score: info.score,
    scorePercentage: info.scorePercentage,
    rawScore: info.rawScore,
    maxRawScore: info.maxRawScore,
    correctCount: info.correctCount,
    totalQuestions: info.totalQuestions ?? 0,
    timeSpentSeconds: info.timeSpentSeconds ?? 0,
    startedAt: info.startedAt,
    deadlineAt: info.deadlineAt ?? null,
    submittedAt: info.submittedAt,
    orderedQuestionIds: info.orderedQuestionIds || [],
    scoreReleased: info.scoreReleased,
    answersReleased: info.answersReleased,
    resultPolicy: info.resultPolicy,
    resultAvailableAt: info.resultAvailableAt,
    variantId: info.variantId,
    variantCode: info.variantCode
  };
}

export async function fetchSessionAnswerKeys(sessionId: number): Promise<SessionAnswerKeysData> {
  const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/answer-keys`);
  if (res.status === 403) {
    const errJson = await res.json().catch(() => null);
    const code = errJson?.error?.code;
    const err = new Error(errJson?.error?.message || 'Đáp án chưa được công bố theo chính sách ca thi') as Error & {
      code?: string;
      status?: number;
    };
    err.code = code || 'RESULT_NOT_RELEASED';
    err.status = 403;
    throw err;
  }
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải đáp án chi tiết (HTTP ${res.status})`));
  }
  const json = await res.json();
  const data = json?.data;
  const rawQs = Array.isArray(data?.questions) ? data.questions : [];
  return {
    sessionId: data?.sessionId ?? sessionId,
    examId: data?.examId ?? 1,
    questions: rawQs.map((q: any) => ({
      questionId: q.questionId ?? q.id,
      correctOptionIds: q.correctOptionIds,
      correctTrueFalse: q.correctTrueFalse,
      correctShortAnswer: q.correctShortAnswer,
      correctMatching: q.correctMatching,
      explanation: q.explanation
    }))
  };
}

export const fetchExamAnswerKey = fetchSessionAnswerKeys;

export async function requestAiExplanation(payload: AiExplanationPayload): Promise<AiExplanationResponse> {
  const res = await authenticatedFetch(`${BASE_URL}/ai/explain`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải giải thích AI (HTTP ${res.status})`));
  }
  const json = await res.json();
  if (!json?.data) {
    throw new Error('Phản hồi giải thích AI không hợp lệ từ máy chủ');
  }
  return json.data;
}

export async function fetchMyWeakTopics(limit = 4): Promise<import('../types/student-cbt').WeakTopicStat[]> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/my-stats/weak-topics?limit=${limit}`);
    if (!res.ok) return [];
    const json = await res.json();
    return Array.isArray(json?.data) ? json.data : [];
  } catch {
    return [];
  }
}

export async function createStudentTicket(payload: StudentTicketPayload): Promise<StudentTicketResult> {
  const res = await authenticatedFetch(`${BASE_URL}/tickets`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Gửi phản ánh thất bại (HTTP ${res.status})`));
  }
  const json = await res.json();
  if (!json?.data) {
    throw new Error('Phản hồi tạo ticket không hợp lệ từ máy chủ');
  }
  return json.data;
}

// -------------------------------------------------------------
// P2: Dự đoán Trúng tuyển Đại học (Issue #15)
// -------------------------------------------------------------

export async function predictUniversityAdmission(
  payload: AdmissionPredictionRequest
): Promise<AdmissionPredictionResponse> {
  const res = await authenticatedFetch(`${BASE_URL}/admissions/predict`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể dự đoán điểm chuẩn đại học (HTTP ${res.status})`));
  }
  const json = await res.json();
  const d = json?.data;
  if (!d) {
    throw new Error('Phản hồi dự đoán tuyển sinh không hợp lệ từ máy chủ');
  }
  const rawList = Array.isArray(d.items)
    ? d.items
    : Array.isArray(d.predictions)
    ? d.predictions
    : [];
  const items: AdmissionPredictionItem[] = rawList.map((row: Record<string, unknown>) => ({
    id: Number(row.id ?? row.benchmarkId ?? 0) || undefined,
    universityCode: String(row.universityCode ?? ''),
    universityName: String(row.universityName ?? ''),
    majorCode: String(row.majorCode ?? ''),
    majorName: String(row.majorName ?? ''),
    subjectCombo: String(row.subjectCombo ?? ''),
    year: Number(row.year ?? 2025),
    cutoffScore: Number(row.cutoffScore ?? 0),
    delta: Number(row.delta ?? 0),
    tier: (row.tier || row.classification || 'RISK') as 'SAFE' | 'FIT' | 'RISK',
    notes: (row.notes as string | null | undefined) ?? null
  }));
  return {
    totalScore: Number(d.totalScore ?? payload.totalScore),
    subjectCombo: typeof d.subjectCombo === 'string' ? d.subjectCombo : payload.subjectCombo,
    items,
    safeCount: Number(d.safeCount ?? items.filter(i => i.tier === 'SAFE').length),
    fitCount: Number(d.fitCount ?? items.filter(i => i.tier === 'FIT').length),
    riskCount: Number(d.riskCount ?? items.filter(i => i.tier === 'RISK').length)
  };
}

// -------------------------------------------------------------
// P4: Giám sát Chống Gian lận / Proctoring (Issue #17)
// -------------------------------------------------------------

export async function reportSessionViolation(
  sessionId: number,
  payload: SessionViolationPayload
): Promise<SessionViolationResponse> {
  const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/violations`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể ghi nhận vi phạm quy chế (${res.status})`));
  }
  const json = await res.json();
  if (!json?.data) {
    throw new Error('Phản hồi proctoring không hợp lệ từ máy chủ');
  }
  return json.data;
}

// -------------------------------------------------------------
// Commercial Packages, VietQR Payments & Entitlements (MON-1/MON-2)
// -------------------------------------------------------------

function mapPackageSummary(p: any): PackageSummaryItem {
  return {
    id: Number(p.id),
    code: String(p.code || ''),
    name: String(p.name || ''),
    description: p.description ?? null,
    packageType: p.packageType || 'COMBO_PACK',
    subjectId: p.subjectId !== undefined && p.subjectId !== null ? Number(p.subjectId) : null,
    price: Number(p.price ?? 0),
    originalPrice: p.originalPrice !== undefined && p.originalPrice !== null ? Number(p.originalPrice) : null,
    examCount: Number(p.examCount ?? 0),
    durationDays: p.durationDays !== undefined && p.durationDays !== null ? Number(p.durationDays) : null,
    aiDailyQuota: p.aiDailyQuota !== undefined && p.aiDailyQuota !== null ? Number(p.aiDailyQuota) : null,
    isActive: p.isActive !== undefined ? Boolean(p.isActive) : true,
    createdAt: p.createdAt ?? null,
    updatedAt: p.updatedAt ?? null
  };
}

function mapPackageDetail(p: any): PackageDetailItem {
  return {
    ...mapPackageSummary(p),
    exams: Array.isArray(p.exams)
      ? p.exams.map((ex: any) => ({
          id: Number(ex.id),
          examCode: String(ex.examCode || `VSAT_${ex.id}`),
          title: String(ex.title || ''),
          subjectId: Number(ex.subjectId ?? 1),
          difficulty: ex.difficulty,
          pricingType: ex.pricingType,
          price: ex.price !== undefined && ex.price !== null ? Number(ex.price) : 0
        }))
      : []
  };
}

function mapPaymentOrder(o: any): PaymentOrderItem {
  return {
    transactionId: Number(o.transactionId ?? o.id ?? 0),
    orderCode: String(o.orderCode || o.transactionCode || ''),
    amount: Number(o.amount ?? 0),
    status: o.status || 'PENDING',
    examId: o.examId !== undefined && o.examId !== null ? Number(o.examId) : null,
    packageId: o.packageId !== undefined && o.packageId !== null ? Number(o.packageId) : null,
    itemName: o.itemName ?? null,
    paymentMethod: o.paymentMethod ?? 'VIETQR',
    provider: o.provider ?? 'VIETQR',
    bankCode: o.bankCode ?? null,
    accountNumber: o.accountNumber ?? null,
    accountName: o.accountName ?? null,
    transferContent: o.transferContent ?? o.orderCode ?? null,
    qrImageUrl: o.qrImageUrl ?? o.qrUrl ?? null,
    qrUrl: o.qrUrl ?? o.qrImageUrl ?? null,
    expiresAt: o.expiresAt ?? null,
    paidAt: o.paidAt ?? null,
    createdAt: o.createdAt ?? null
  };
}

function mapTransaction(t: any): TransactionItem {
  return {
    id: Number(t.id),
    transactionCode: String(t.transactionCode || ''),
    userId: Number(t.userId ?? 0),
    transactionType: String(t.transactionType || 'PACKAGE'),
    amount: Number(t.amount ?? 0),
    receivedAmount: t.receivedAmount !== undefined && t.receivedAmount !== null ? Number(t.receivedAmount) : null,
    status: t.status || 'PENDING',
    examId: t.examId !== undefined && t.examId !== null ? Number(t.examId) : null,
    packageId: t.packageId !== undefined && t.packageId !== null ? Number(t.packageId) : null,
    description: t.description ?? null,
    paymentMethod: t.paymentMethod ?? null,
    provider: t.provider ?? null,
    providerTxId: t.providerTxId ?? null,
    expiresAt: t.expiresAt ?? null,
    paidAt: t.paidAt ?? null,
    createdAt: t.createdAt ?? null
  };
}

function mapEntitlement(a: any): UserExamAccessItem {
  return {
    id: Number(a.id),
    userId: Number(a.userId ?? 0),
    examId: Number(a.examId ?? 0),
    examCode: a.examCode ?? null,
    examTitle: a.examTitle ?? null,
    packageId: a.packageId !== undefined && a.packageId !== null ? Number(a.packageId) : null,
    transactionId: a.transactionId !== undefined && a.transactionId !== null ? Number(a.transactionId) : null,
    grantedBy: a.grantedBy !== undefined && a.grantedBy !== null ? Number(a.grantedBy) : null,
    grantedAt: a.grantedAt ?? null,
    expiresAt: a.expiresAt ?? null,
    maxAttempts: a.maxAttempts !== undefined && a.maxAttempts !== null ? Number(a.maxAttempts) : null,
    usedAttempts: a.usedAttempts !== undefined && a.usedAttempts !== null ? Number(a.usedAttempts) : 0,
    revokedAt: a.revokedAt ?? null,
    active: Boolean(a.active)
  };
}

export async function fetchPublicPackages(): Promise<PackageSummaryItem[]> {
  const res = await safeFetch(`${BASE_URL}/packages`, {
    headers: { Accept: 'application/json' }
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải danh sách gói ôn thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  const list = json?.data;
  return Array.isArray(list) ? list.map(mapPackageSummary) : [];
}

export async function fetchPublicPackageDetail(id: number): Promise<PackageDetailItem> {
  const res = await safeFetch(`${BASE_URL}/packages/${id}`, {
    headers: { Accept: 'application/json' }
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải chi tiết gói ôn thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  if (!json?.data) {
    throw new Error('Phản hồi chi tiết gói ôn thi không hợp lệ.');
  }
  return mapPackageDetail(json.data);
}

export async function createPaymentOrder(payload: {
  examId?: number;
  packageId?: number;
}): Promise<PaymentOrderItem> {
  const res = await authenticatedFetch(`${BASE_URL}/payments/orders`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tạo đơn thanh toán VietQR (HTTP ${res.status})`));
  }
  const json = await res.json();
  if (!json?.data) {
    throw new Error('Phản hồi đơn thanh toán không hợp lệ.');
  }
  return mapPaymentOrder(json.data);
}

export async function fetchPaymentOrder(orderCode: string): Promise<PaymentOrderItem> {
  const res = await authenticatedFetch(`${BASE_URL}/payments/orders/${encodeURIComponent(orderCode)}`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể kiểm tra trạng thái đơn hàng (HTTP ${res.status})`));
  }
  const json = await res.json();
  if (!json?.data) {
    throw new Error('Phản hồi trạng thái đơn hàng không hợp lệ.');
  }
  return mapPaymentOrder(json.data);
}

export async function cancelPaymentOrder(orderCode: string): Promise<PaymentOrderItem> {
  const res = await authenticatedFetch(`${BASE_URL}/payments/orders/${encodeURIComponent(orderCode)}/cancel`, {
    method: 'POST'
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể hủy đơn hàng (HTTP ${res.status})`));
  }
  const json = await res.json();
  if (!json?.data) {
    throw new Error('Phản hồi hủy đơn hàng không hợp lệ.');
  }
  return mapPaymentOrder(json.data);
}

export async function fetchMyEntitlements(): Promise<UserExamAccessItem[]> {
  const res = await authenticatedFetch(`${BASE_URL}/entitlements/me`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải danh sách đề đã mở khóa (HTTP ${res.status})`));
  }
  const json = await res.json();
  return Array.isArray(json?.data) ? json.data.map(mapEntitlement) : [];
}

export async function fetchMyTransactions(page = 0, size = 20): Promise<PageResult<TransactionItem>> {
  const res = await authenticatedFetch(`${BASE_URL}/entitlements/me/transactions?page=${page}&size=${size}`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải lịch sử giao dịch (HTTP ${res.status})`));
  }
  const json = await res.json();
  const data = json?.data;
  const content = Array.isArray(data?.content) ? data.content.map(mapTransaction) : [];
  return {
    content,
    totalElements: Number(data?.totalElements ?? content.length),
    totalPages: Number(data?.totalPages ?? 1),
    page: Number(data?.number ?? page),
    size: Number(data?.size ?? size)
  };
}

// -------------------------------------------------------------
// Admin Commerce & Audit Logs Endpoints
// -------------------------------------------------------------

export async function fetchAdminPackages(page = 0, size = 30): Promise<PageResult<PackageSummaryItem>> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/packages?page=${page}&size=${size}`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải danh sách gói đề thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  const data = json?.data;
  const content = Array.isArray(data?.content)
    ? data.content.map(mapPackageSummary)
    : Array.isArray(data)
    ? data.map(mapPackageSummary)
    : [];
  return {
    content,
    totalElements: Number(data?.totalElements ?? content.length),
    totalPages: Number(data?.totalPages ?? 1),
    page: Number(data?.number ?? page),
    size: Number(data?.size ?? size)
  };
}

export async function fetchAdminPackageDetail(id: number): Promise<PackageDetailItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/packages/${id}`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải chi tiết gói đề thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  return mapPackageDetail(json.data);
}

export async function createAdminPackage(payload: AdminPackagePayload): Promise<PackageDetailItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/packages`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tạo gói đề thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  return mapPackageDetail(json.data);
}

export async function updateAdminPackage(id: number, payload: AdminPackageUpdateRequest): Promise<PackageDetailItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/packages/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể cập nhật gói đề thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  return mapPackageDetail(json.data);
}

export async function setAdminPackageStatus(id: number, active: boolean): Promise<PackageDetailItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/packages/${id}/status?active=${active}`, {
    method: 'PATCH'
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể đổi trạng thái gói đề thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  return mapPackageDetail(json.data);
}

export async function fetchAdminTransactions(params?: {
  status?: string;
  page?: number;
  size?: number;
}): Promise<PageResult<TransactionItem>> {
  const qs = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') qs.set('status', params.status);
  qs.set('page', String(params?.page ?? 0));
  qs.set('size', String(params?.size ?? 20));

  const res = await authenticatedFetch(`${BASE_URL}/admin/transactions?${qs.toString()}`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải danh sách giao dịch (HTTP ${res.status})`));
  }
  const json = await res.json();
  const data = json?.data;
  const content = Array.isArray(data?.content) ? data.content.map(mapTransaction) : [];
  return {
    content,
    totalElements: Number(data?.totalElements ?? content.length),
    totalPages: Number(data?.totalPages ?? 1),
    page: Number(data?.number ?? (params?.page ?? 0)),
    size: Number(data?.size ?? (params?.size ?? 20))
  };
}

export async function approveAdminTransaction(id: number, note?: string): Promise<TransactionItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/transactions/${id}/approve`, {
    method: 'POST',
    body: JSON.stringify({ note: note?.trim() || undefined })
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể duyệt giao dịch (HTTP ${res.status})`));
  }
  const json = await res.json();
  return mapTransaction(json.data);
}

export async function rejectAdminTransaction(id: number, note?: string): Promise<TransactionItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/transactions/${id}/reject`, {
    method: 'POST',
    body: JSON.stringify({ note: note?.trim() || undefined })
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể từ chối giao dịch (HTTP ${res.status})`));
  }
  const json = await res.json();
  return mapTransaction(json.data);
}

export async function grantAdminEntitlement(payload: {
  userId: number;
  examId?: number;
  packageId?: number;
  durationDays?: number;
  maxAttempts?: number;
  amount?: number;
  note?: string;
}): Promise<UserExamAccessItem[]> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/entitlements/grant`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể cấp quyền truy cập đề thi (HTTP ${res.status})`));
  }
  const json = await res.json();
  return Array.isArray(json?.data) ? json.data.map(mapEntitlement) : [];
}

export async function revokeAdminEntitlement(payload: {
  userId: number;
  examId: number;
}): Promise<void> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/entitlements/revoke`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể thu hồi quyền truy cập (HTTP ${res.status})`));
  }
}

export async function fetchUserEntitlements(userId: number): Promise<UserExamAccessItem[]> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/entitlements/users/${userId}`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải quyền truy cập của người dùng #${userId} (HTTP ${res.status})`));
  }
  const json = await res.json();
  return Array.isArray(json?.data) ? json.data.map(mapEntitlement) : [];
}

export async function fetchAdminAuditLogs(params?: {
  action?: string;
  entityType?: string;
  page?: number;
  size?: number;
}): Promise<PageResult<AuditLogItem>> {
  const qs = new URLSearchParams();
  if (params?.action && params.action !== 'ALL') qs.set('action', params.action);
  if (params?.entityType && params.entityType !== 'ALL') qs.set('entityType', params.entityType);
  qs.set('page', String(params?.page ?? 0));
  qs.set('size', String(params?.size ?? 25));

  const res = await authenticatedFetch(`${BASE_URL}/admin/audit-logs?${qs.toString()}`);
  if (!res.ok) {
    throw new Error(await extractApiError(res, `Không thể tải nhật ký kiểm toán (HTTP ${res.status})`));
  }
  const json = await res.json();
  const data = json?.data;
  const rawList = Array.isArray(data?.content) ? data.content : Array.isArray(data) ? data : [];
  const content: AuditLogItem[] = rawList.map((row: any) => ({
    id: Number(row.id ?? 0),
    userId: row.actorUserId ?? row.userId ?? row.user_id ?? null,
    userEmail: row.actorEmail ?? row.userEmail ?? row.user_email ?? null,
    userFullName: row.actorFullName ?? row.userFullName ?? row.user_full_name ?? null,
    action: String(row.action || 'UNKNOWN'),
    entityType: String(row.entityType ?? row.entity_type ?? 'SYSTEM'),
    entityId: row.entityId ?? row.entity_id ?? null,
    oldValue: row.oldValue ?? row.old_value ?? null,
    newValue: row.newValue ?? row.new_value ?? null,
    ipAddress: row.ipAddress ?? row.ip_address ?? null,
    userAgent: row.userAgent ?? row.user_agent ?? null,
    description: row.description ?? null,
    createdAt: row.createdAt ?? row.created_at ?? null
  }));
  return {
    content,
    totalElements: Number(data?.totalElements ?? content.length),
    totalPages: Number(data?.totalPages ?? 1),
    page: Number(data?.number ?? (params?.page ?? 0)),
    size: Number(data?.size ?? (params?.size ?? 25))
  };
}


