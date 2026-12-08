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
  ScoringProfileItem
} from '../types/exam';
import type {
  PublicExamSummary,
  PublicExamWindow,
  StartSessionPayload,
  StudentSessionInfo,
  StudentQuestionContent,
  SaveSessionAnswerPayload,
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
  avatarUrl?: string | null;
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

  let res = await fetch(url, options);
  if (res.status === 401) {
    const newToken = await refreshSession();
    if (newToken) {
      const retryHeaders = {
        ...options.headers,
        'Authorization': `Bearer ${newToken}`
      };
      res = await fetch(url, { ...options, headers: retryHeaders });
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

export const fallbackExams: ExamItem[] = [
  {
    id: 23,
    examCode: 'VSAT_2026_TOAN_01',
    title: 'Đề thi thử V-SAT Toán - Đề số 1 (Quy chuẩn 2026)',
    subjectId: 1,
    subjectName: 'Toán học',
    questionCount: 25,
    durationMinutes: 90,
    difficulty: 'HARD',
    pricingType: 'FREE',
    status: 'PUBLISHED',
    tags: 'vsat,2026,toan',
    totalAttempts: 1284,
    avgScore: 104.5,
    updatedAt: '06/10/2026'
  },
  {
    id: 24,
    examCode: 'VSAT_2026_TOAN_02',
    title: 'Đề thi thử V-SAT Toán - Đề số 2 (Ma trận chuẩn hóa)',
    subjectId: 1,
    subjectName: 'Toán học',
    questionCount: 25,
    durationMinutes: 90,
    difficulty: 'MEDIUM',
    pricingType: 'FREE',
    status: 'DRAFT',
    tags: 'vsat,2026,toan',
    totalAttempts: 412,
    avgScore: 98.2,
    updatedAt: '05/10/2026'
  },
  {
    id: 25,
    examCode: 'VSAT_2026_ANH_01',
    title: 'Đề thi thử V-SAT Tiếng Anh - Đề số 1',
    subjectId: 2,
    subjectName: 'Tiếng Anh',
    questionCount: 25,
    durationMinutes: 60,
    difficulty: 'MEDIUM',
    pricingType: 'FREE',
    status: 'PUBLISHED',
    tags: 'vsat,2026,tienganh',
    totalAttempts: 876,
    avgScore: 112.0,
    updatedAt: '04/10/2026'
  },
  {
    id: 26,
    examCode: 'VSAT_2026_LY_01',
    title: 'Đề thi thử V-SAT Vật lí - Đề số 1',
    subjectId: 3,
    subjectName: 'Vật lí',
    questionCount: 25,
    durationMinutes: 60,
    difficulty: 'HARD',
    pricingType: 'FREE',
    status: 'PENDING_REVIEW',
    tags: 'vsat,2026,vatli',
    totalAttempts: 189,
    avgScore: 88.5,
    updatedAt: '03/10/2026'
  }
];

export const fallbackBlueprints: BlueprintItem[] = [
  {
    id: 1,
    code: 'VSAT_2026_BP_MATH',
    name: 'Ma trận V-SAT Toán học chuẩn 2026 (GDPT 2018)',
    subjectId: 1,
    subjectCode: 'MATH',
    subjectName: 'Toán học',
    totalQuestions: 25,
    maxRawScore: 150.0,
    version: 1,
    cells: [
      { id: 1, topicId: 1, topicName: 'Phần I: Đúng / Sai', questionType: 'TRUE_FALSE', cognitiveLevel: 'UNDERSTANDING', difficulty: 'MEDIUM', questionCount: 9 },
      { id: 2, topicId: 2, topicName: 'Phần II: MCQ 4 lựa chọn', questionType: 'SINGLE_CHOICE', cognitiveLevel: 'RECOGNITION', difficulty: 'EASY', questionCount: 6 },
      { id: 3, topicId: 3, topicName: 'Phần III: Ghép hợp', questionType: 'MATCHING', cognitiveLevel: 'APPLICATION', difficulty: 'HARD', questionCount: 5 },
      { id: 4, topicId: 4, topicName: 'Phần IV: Điền số', questionType: 'SHORT_ANSWER', cognitiveLevel: 'HIGH_APPLICATION', difficulty: 'VERY_HARD', questionCount: 5 }
    ]
  },
  {
    id: 2,
    code: 'VSAT_2026_BP_ENG',
    name: 'Ma trận V-SAT Tiếng Anh chuẩn 2026 (GDPT 2018)',
    subjectId: 2,
    subjectCode: 'ENG',
    subjectName: 'Tiếng Anh',
    totalQuestions: 25,
    maxRawScore: 150.0,
    version: 1,
    cells: [
      { id: 5, topicId: 5, topicName: 'Phần I: Đúng / Sai', questionType: 'TRUE_FALSE', cognitiveLevel: 'UNDERSTANDING', difficulty: 'MEDIUM', questionCount: 9 },
      { id: 6, topicId: 6, topicName: 'Phần II: MCQ 4 lựa chọn', questionType: 'SINGLE_CHOICE', cognitiveLevel: 'RECOGNITION', difficulty: 'EASY', questionCount: 6 },
      { id: 7, topicId: 7, topicName: 'Phần III: Ghép hợp', questionType: 'MATCHING', cognitiveLevel: 'APPLICATION', difficulty: 'HARD', questionCount: 5 },
      { id: 8, topicId: 8, topicName: 'Phần IV: Điền số', questionType: 'SHORT_ANSWER', cognitiveLevel: 'HIGH_APPLICATION', difficulty: 'VERY_HARD', questionCount: 5 }
    ]
  }
];

export const fallbackQuestions: FullQuestionItem[] = [
  {
    id: 1,
    questionCode: 'MATH_TF_001',
    subjectId: 1,
    subjectName: 'Toán học',
    topicName: 'Giải tích',
    questionType: 'TRUE_FALSE',
    cognitiveLevel: 'UNDERSTANDING',
    difficulty: 'HARD',
    questionText: 'Cho hàm số $f(x) = x^3 - 3x^2 + 2$ liên tục trên $[-1; 3]$ có đồ thị $(C)$. Xét tính Đúng/Sai của các khẳng định sau:',
    explanation: 'Đạo hàm f\'(x) = 3x^2 - 6x = 3x(x - 2). Dấu đạo hàm: đồng biến trên (-inf; 0) và (2; +inf), nghịch biến trên (0; 2).',
    status: 'APPROVED',
    rawPoints: 6.0,
    updatedAt: '06/10/2026',
    trueFalseItems: [
      { key: 'a', text: 'Hàm số $f(x)$ đồng biến trên khoảng $(2; +\\infty)$', isCorrect: true },
      { key: 'b', text: 'Điểm cực đại của đồ thị $(C)$ là $A(0; 2)$', isCorrect: true },
      { key: 'c', text: 'Phương trình $f(x) = 0$ có đúng 3 nghiệm thực phân biệt', isCorrect: true },
      { key: 'd', text: 'Giá trị nhỏ nhất của hàm số $f(x)$ trên $[-1; 3]$ bằng $-2$', isCorrect: true }
    ]
  },
  {
    id: 2,
    questionCode: 'MATH_MCQ_001',
    subjectId: 1,
    subjectName: 'Toán học',
    topicName: 'Tích phân',
    questionType: 'SINGLE_CHOICE',
    cognitiveLevel: 'RECOGNITION',
    difficulty: 'EASY',
    questionText: 'Cho tích phân $I = \\int_{0}^{1} (2x+1)e^x dx$. Giá trị của $I$ bằng:',
    explanation: 'Đặt u = 2x+1, dv = e^x dx. Suy ra I = [(2x+1)e^x]_0^1 - 2\\int_0^1 e^x dx = e + 1.',
    status: 'APPROVED',
    rawPoints: 6.0,
    updatedAt: '05/10/2026',
    options: [
      { label: 'A', text: '$e + 1$', isCorrect: true },
      { label: 'B', text: '$2e - 1$', isCorrect: false },
      { label: 'C', text: '$2e + 1$', isCorrect: false },
      { label: 'D', text: '$e - 2$', isCorrect: false }
    ]
  },
  {
    id: 3,
    questionCode: 'PHY_MATCH_001',
    subjectId: 3,
    subjectName: 'Vật lí',
    topicName: 'Dao động điều hòa',
    questionType: 'MATCHING',
    cognitiveLevel: 'APPLICATION',
    difficulty: 'MEDIUM',
    questionText: 'Ghép mỗi đại lượng vật lí trong phương trình li độ dao động $x = A\\cos(\\omega t + \\varphi)$ ở Cột 1 với biểu thức tương ứng ở Cột 2:',
    explanation: 'Vận tốc v = -\\omega A\\sin(\\omega t + \\varphi), gia tốc a = -\\omega^2 x, cơ năng cực đại W = 1/2 m \\omega^2 A^2.',
    status: 'APPROVED',
    rawPoints: 6.0,
    updatedAt: '04/10/2026',
    matchingPairs: [
      { left: '1. Vận tốc tức thời $v$', right: 'A. $-\\omega A\\sin(\\omega t + \\varphi)$' },
      { left: '2. Gia tốc tức thời $a$', right: 'B. $-\\omega^2 x$' },
      { left: '3. Động năng cực đại $W_{d\\max}$', right: 'C. $\\frac{1}{2}m\\omega^2 A^2$' },
      { left: '4. Chu kỳ dao động $T$', right: 'D. $\\frac{2\\pi}{\\omega}$' }
    ]
  },
  {
    id: 4,
    questionCode: 'CHEM_SA_001',
    subjectId: 4,
    subjectName: 'Hóa học',
    topicName: 'Kim loại & Phản ứng oxi hóa khử',
    questionType: 'SHORT_ANSWER',
    cognitiveLevel: 'HIGH_APPLICATION',
    difficulty: 'VERY_HARD',
    questionText: 'Hòa tan hoàn toàn $5.4\\text{ g}$ bột nhôm $(\\text{Al})$ vào lượng dư dung dịch $\\text{HCl}$, thu được $V\\text{ lít}$ khí $\\text{H}_2$ ở điều kiện chuẩn ($25^\\circ\\text{C}, 1\\text{ bar}$, biết $1\\text{ mol}$ khí $= 24.79\\text{ lít}$). Tính $V$ (làm tròn 2 chữ số thập phân).',
    explanation: 'n_Al = 5.4 / 27 = 0.2 mol. Phương trình: 2Al + 6HCl -> 2AlCl3 + 3H2. n_H2 = 0.3 mol. V = 0.3 * 24.79 = 7.437 ~ 7.44 lít.',
    status: 'APPROVED',
    rawPoints: 6.0,
    updatedAt: '03/10/2026',
    shortAnswerKey: {
      acceptedAnswer: '7.44',
      tolerance: 0.05,
      unit: 'lít'
    }
  },
  {
    id: 5,
    questionCode: 'MATH_TF_002',
    subjectId: 1,
    subjectName: 'Toán học',
    topicName: 'Hình học không gian Oxyz',
    questionType: 'TRUE_FALSE',
    cognitiveLevel: 'APPLICATION',
    difficulty: 'HARD',
    questionText: 'Trong không gian $Oxyz$, cho mặt cầu $(S): x^2 + y^2 + z^2 - 2x + 4y - 6z - 11 = 0$ và mặt phẳng $(P): 2x - 2y + z + 1 = 0$. Xét tính Đúng/Sai:',
    explanation: 'Tâm I(1; -2; 3), bán kính R = sqrt(1 + 4 + 9 + 11) = 5. Khoảng cách d(I, (P)) = 10 / 3.',
    status: 'PENDING_REVIEW',
    rawPoints: 6.0,
    updatedAt: '02/10/2026',
    trueFalseItems: [
      { key: 'a', text: 'Tâm của mặt cầu $(S)$ là điểm $I(1; -2; 3)$', isCorrect: true },
      { key: 'b', text: 'Bán kính của mặt cầu $(S)$ là $R = 5$', isCorrect: true },
      { key: 'c', text: 'Khoảng cách từ tâm $I$ đến mặt phẳng $(P)$ bằng $3$', isCorrect: false },
      { key: 'd', text: 'Mặt phẳng $(P)$ cắt mặt cầu $(S)$ theo thiết diện là đường tròn', isCorrect: true }
    ]
  }
];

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
    durationMinutes: item.durationMinutes || 90,
    difficulty: item.difficulty || 'MEDIUM',
    pricingType: item.pricingType || 'FREE',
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
          subjectName: item.subjectCode || getSubjectNameById(item.subjectId || 1),
          description: item.description,
          questionCount: item.questionCount ?? 0,
          durationMinutes: item.durationMinutes,
          difficulty: item.difficulty,
          pricingType: item.pricingType || 'FREE',
          status: item.status,
          tags: item.tags,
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
  const payload = {
    examCode: exam.examCode || `VSAT_2026_MOCK_${Date.now() % 10000}`,
    title: exam.title || 'Đề thi thử V-SAT 2026',
    subjectId: exam.subjectId || 1,
    description: exam.description || 'Đề thi chuẩn hóa V-SAT 2026',
    durationMinutes: exam.durationMinutes || (exam.subjectId === 1 || exam.subjectId === 8 ? 90 : 60),
    difficulty: exam.difficulty || 'HARD',
    pricingType: 'FREE',
    price: 0,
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
    status: created.status || 'DRAFT',
    questionCount: created.questionCount || 0,
    lockVersion: created.lockVersion ?? 0,
    scoringProfileCode: created.scoringProfileCode || exam.scoringProfileCode
  } as ExamDetail;
}

export async function updateExam(id: number, exam: Partial<ExamDetail>): Promise<void> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${id}`, {
    method: 'PUT',
    body: JSON.stringify({
      title: exam.title,
      subjectId: exam.subjectId,
      description: exam.description,
      durationMinutes: exam.durationMinutes,
      difficulty: exam.difficulty,
      tags: exam.tags,
      scoringProfileCode: exam.scoringProfileCode,
      lockVersion: exam.lockVersion
    })
  });
  if (res.status === 409) {
    const errJson = await res.json().catch(() => ({}));
    const message = errJson?.error?.message || 'Xung đột chỉnh sửa đồng thời (CONCURRENT_MODIFICATION). Đề thi đã được người khác cập nhật trước đó, vui lòng tải lại trang.';
    alert(message);
    throw new Error(message);
  }
  if (!res.ok) {
    const errJson = await res.json().catch(() => ({}));
    throw new Error(errJson?.error?.message || errJson?.message || `Không thể cập nhật đề thi (HTTP ${res.status})`);
  }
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
      throw new Error('Chỉ SUPER_ADMIN được phát hành đề');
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
  const query = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') query.append('status', params.status);
  if (params?.subjectId) query.append('subjectId', params.subjectId.toString());
  if (params?.questionType && params.questionType !== 'ALL') query.append('questionType', params.questionType);
  if (params?.q) query.append('q', params.q);

  const res = await authenticatedFetch(`${BASE_URL}/admin/questions/picker?${query.toString()}`);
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
    topicName: 'Kiến thức cốt lõi',
    questionType: q.questionType || 'SINGLE_CHOICE',
    cognitiveLevel: q.cognitiveLevel || 'UNDERSTANDING',
    difficulty: q.difficulty || 'MEDIUM',
    questionText: q.questionTextSnippet || 'Nội dung câu hỏi...',
    status: q.status || 'APPROVED',
    rawPoints: 6.0,
    audioUrl: q.audioUrl || q.questionGroup?.audioUrl,
    updatedAt: q.updatedAt ? q.updatedAt.substring(0, 10) : ''
  }));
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

  const rawOptions = q.options || [];
  let trueFalseItems = q.trueFalseItems;
  let matchingPairs = q.matchingPairs;
  let shortAnswerKey = q.shortAnswerKey;

  if (q.questionType === 'TRUE_FALSE' && (!trueFalseItems || trueFalseItems.length === 0) && rawOptions.length > 0) {
    trueFalseItems = rawOptions.map((opt: any, idx: number) => ({
      key: (opt.optionLabel || String.fromCharCode(97 + idx)).toLowerCase(),
      text: opt.optionText || '',
      isCorrect: Boolean(opt.isCorrect)
    }));
  }

  if (q.questionType === 'MATCHING' && (!matchingPairs || matchingPairs.length === 0) && rawOptions.length > 0) {
    matchingPairs = rawOptions.map((opt: any, idx: number) => {
      const parts = (opt.optionText || '').split('⇄').map((s: string) => s.trim());
      return {
        left: parts[0] || opt.optionLabel || `${idx + 1}. `,
        right: parts[1] || ''
      };
    });
  }

  if (q.questionType === 'SHORT_ANSWER' && !shortAnswerKey && rawOptions.length > 0) {
    shortAnswerKey = {
      acceptedAnswer: rawOptions[0].optionText || '',
      tolerance: 0,
      unit: ''
    };
  }

  const audioUrl = q.audioUrl || q.questionGroup?.audioUrl || undefined;
  const audioObjectKey = (q as any).audioObjectKey || q.questionGroup?.audioObjectKey || undefined;
  const maxPlays = q.maxPlays || q.questionGroup?.maxPlays || 2;
  const lockVersion = q.lockVersion !== undefined ? q.lockVersion : 1;

  const questionGroup = q.questionGroup
    ? {
        ...q.questionGroup,
        audioUrl: audioUrl || q.questionGroup.audioUrl,
        audioObjectKey: audioObjectKey || q.questionGroup.audioObjectKey,
        audioProtected: Boolean(q.questionGroup.audioProtected || audioObjectKey),
        maxPlays
      }
    : ((audioUrl || audioObjectKey) ? {
        id: q.questionGroupId || 0,
        audioUrl,
        audioObjectKey,
        audioProtected: Boolean(audioObjectKey),
        maxPlays
      } : undefined);

  return {
    id: q.id,
    questionCode: q.questionCode,
    subjectId: q.subjectId,
    subjectName: getSubjectNameById(q.subjectId || 1),
    topicId: q.topicId,
    questionGroupId: q.questionGroupId,
    questionGroup,
    questionType: q.questionType,
    cognitiveLevel: q.cognitiveLevel || "UNDERSTANDING",
    difficulty: q.difficulty,
    questionText: q.questionText || "",
    imageUrl: q.imageUrl || undefined,
    explanation: q.explanation || "",
    status: q.status,
    rawPoints: q.rawPoints || 6.0,
    lockVersion,
    audioUrl,
    audioObjectKey,
    maxPlays,
    updatedAt: q.updatedAt ? q.updatedAt.substring(0, 10) : undefined,
    options: rawOptions.map((opt: any) => ({
      label: opt.optionLabel,
      text: opt.optionText,
      isCorrect: opt.isCorrect
    })),
    trueFalseItems,
    matchingPairs,
    shortAnswerKey
  } as FullQuestionItem;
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
    return {
      ...q,
      id: created.id,
      questionCode: created.questionCode,
      status: created.status || 'DRAFT',
      lockVersion: created.lockVersion || 1,
      imageUrl: created.imageUrl || q.imageUrl,
      audioUrl: created.audioUrl || created.questionGroup?.audioUrl || audioUrl,
      audioObjectKey: created.questionGroup?.audioObjectKey || audioObjectKey,
      maxPlays: created.maxPlays || maxPlays
    } as FullQuestionItem;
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
    return json.data as FullQuestionItem;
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
  try {
    const query = new URLSearchParams();
    if (params?.subjectId) query.append('subjectId', params.subjectId.toString());
    if (params?.topicId) query.append('topicId', params.topicId.toString());
    if (params?.questionType) query.append('questionType', params.questionType);
    if (params?.q) query.append('q', params.q);
    query.append('page', (params?.page ?? 0).toString());
    query.append('size', (params?.size ?? 50).toString());

    const res = await authenticatedFetch(`${BASE_URL}/admin/questions/picker?${query.toString()}`);
    if (res.ok) {
      const json = await res.json();
      const content = json.data?.content || json.data;
      if (Array.isArray(content)) {
        return content.map((q: any) => ({
          id: q.id,
          questionCode: q.questionCode || `Q_${q.id}`,
          questionTextSnippet: q.questionTextSnippet || 'Câu hỏi V-SAT...',
          subjectId: q.subjectId,
          topicId: q.topicId,
          questionType: q.questionType || 'SINGLE_CHOICE',
          difficulty: q.difficulty || 'MEDIUM',
          status: q.status || 'APPROVED',
          imageUrl: q.imageUrl
        }));
      }
    }
  } catch (err) {
    console.warn('fetchQuestionPicker failed:', err);
  }

  return [
    { id: 101, questionCode: 'MATH_TF_001', questionTextSnippet: 'Cho hàm số $f(x) = x^3 - 3x^2 + 2$...', subjectId: 1, questionType: 'TRUE_FALSE', difficulty: 'HARD', status: 'APPROVED' },
    { id: 102, questionCode: 'MATH_TF_002', questionTextSnippet: 'Trong không gian $Oxyz$, cho mặt cầu $(S)...$', subjectId: 1, questionType: 'TRUE_FALSE', difficulty: 'MEDIUM', status: 'APPROVED' },
    { id: 103, questionCode: 'MATH_MCQ_001', questionTextSnippet: 'Cho tích phân $I = \\int_{0}^{1} (2x+1)e^x dx$...', subjectId: 1, questionType: 'SINGLE_CHOICE', difficulty: 'EASY', status: 'APPROVED' },
    { id: 104, questionCode: 'PHY_MATCH_001', questionTextSnippet: 'Ghép mỗi đại lượng trong $x = A\\cos(\\omega t + \\varphi)...$', subjectId: 3, questionType: 'MATCHING', difficulty: 'HARD', status: 'APPROVED' },
    { id: 105, questionCode: 'CHEM_SA_001', questionTextSnippet: 'Hòa tan $5.4\\text{ g}$ bột nhôm $(\\text{Al})$ vào dung dịch $\\text{HCl}...$', subjectId: 4, questionType: 'SHORT_ANSWER', difficulty: 'VERY_HARD', status: 'APPROVED' }
  ];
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
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/scoring-profiles`);
    if (res.ok) {
      const json = await res.json();
      if (Array.isArray(json.data) && json.data.length > 0) {
        return json.data;
      }
    }
  } catch (err) {
    console.warn('fetchScoringProfiles failed, using fallback:', err);
  }
  return [
    {
      id: 1,
      code: 'VSAT_2026_DRAFT_SPEC_150',
      name: 'Quy chuẩn khảo sát V-SAT 2026 (Tham chiếu đặc tả nháp)',
      maxRawScore: 150,
      version: 1,
      isActive: true
    }
  ];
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
    throw new Error(`Download template failed with status ${res.status}`);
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

const SCHEDULES_STORAGE_KEY = 'vsat_admin_exam_schedules';

export const initialSchedules: ExamScheduleItem[] = [
  {
    id: 1,
    windowCode: 'CA_VSAT_TOAN_2026_01',
    name: 'Ca thi Khảo sát V-SAT Toán học đợt 1',
    examId: 1,
    examCode: 'VSAT_2026_MATH_01',
    examTitle: 'Đề thi Khảo sát Năng lực V-SAT Toán học 2026',
    subjectId: 1,
    subjectName: 'Toán học',
    mode: 'SCHEDULED_MOCK',
    startAt: '2026-11-05T08:00:00Z',
    endAt: '2026-11-05T09:30:00Z',
    gracePeriodMinutes: 10,
    maxAttempts: 1,
    resultPolicy: 'AFTER_WINDOW_CLOSED',
    status: 'UPCOMING',
    activeCandidates: 45,
    totalSubmissions: 0
  },
  {
    id: 2,
    windowCode: 'CA_VSAT_ANH_2026_PRACTICE',
    name: 'Phòng luyện tập V-SAT Tiếng Anh tự do',
    examId: 2,
    examCode: 'VSAT_2026_ENG_01',
    examTitle: 'Đề thi Luyện tập V-SAT Tiếng Anh chuẩn 2026',
    subjectId: 2,
    subjectName: 'Tiếng Anh',
    mode: 'PRACTICE',
    startAt: '2026-11-01T00:00:00Z',
    endAt: '2026-11-30T23:59:59Z',
    gracePeriodMinutes: 0,
    maxAttempts: 10,
    resultPolicy: 'IMMEDIATE',
    status: 'RUNNING',
    activeCandidates: 128,
    totalSubmissions: 94
  },
  {
    id: 3,
    windowCode: 'CA_VSAT_DEMO_ACTIVE',
    name: 'Ca thi Thử V-SAT Trực tuyến Phòng số 3',
    examId: 1,
    examCode: 'VSAT_2026_MATH_01',
    examTitle: 'Đề thi Khảo sát Năng lực V-SAT Toán học 2026',
    subjectId: 1,
    subjectName: 'Toán học',
    mode: 'SCHEDULED_MOCK',
    startAt: '2026-11-02T08:00:00Z',
    endAt: '2026-11-02T18:00:00Z',
    gracePeriodMinutes: 15,
    maxAttempts: 2,
    resultPolicy: 'IMMEDIATE',
    status: 'RUNNING',
    activeCandidates: 32,
    totalSubmissions: 28
  }
];

export function fetchSchedulesLocal(): ExamScheduleItem[] {
  try {
    const raw = localStorage.getItem(SCHEDULES_STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed) && parsed.length > 0) return parsed;
    }
  } catch {
    // fallback
  }
  try {
    localStorage.setItem(SCHEDULES_STORAGE_KEY, JSON.stringify(initialSchedules));
  } catch {}
  return initialSchedules;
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
    const err = await res.json().catch(() => null);
    throw new Error(err?.message || "Loi tao ca thi (" + res.status + ")");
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
    const err = await res.json().catch(() => null);
    throw new Error(err?.message || "Loi cap nhat ca thi (" + res.status + ")");
  }
  const json = await res.json();
  return json.data;
}

export async function updateScheduleStatus(id: number, status: "UPCOMING" | "RUNNING" | "CLOSED"): Promise<ExamScheduleItem> {
  const res = await authenticatedFetch(BASE_URL + "/admin/exam-windows/" + id + "/status?status=" + status, {
    method: "PATCH"
  });
  if (!res.ok) {
    const err = await res.json().catch(() => null);
    throw new Error(err?.message || "Loi doi trang thai ca thi (" + res.status + ")");
  }
  const json = await res.json();
  return json.data;
}

export async function releaseScheduleResults(id: number, released: boolean): Promise<ExamScheduleItem> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exam-windows/${id}/release-results?released=${released}`, {
    method: 'PATCH'
  });
  if (!res.ok) {
    const err = await res.json().catch(() => null);
    throw new Error(err?.error?.message || err?.message || `Lỗi cập nhật công bố kết quả (${res.status})`);
  }
  const json = await res.json();
  return json.data;
}

export async function deleteSchedule(id: number): Promise<void> {
  const res = await authenticatedFetch(BASE_URL + "/admin/exam-windows/" + id, {
    method: "DELETE"
  });
  if (!res.ok) {
    const err = await res.json().catch(() => null);
    throw new Error(err?.message || "Loi xoa ca thi (" + res.status + ")");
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
    throw new Error('403 Forbidden: Tài khoản hiện tại không có quyền SUPER_ADMIN');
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
    const msg = err?.error?.message || err?.message || (res.status === 403 ? 'Chỉ SUPER_ADMIN mới có quyền khóa tài khoản' : `Khóa tài khoản thất bại (${res.status})`);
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
    const msg = err?.error?.message || err?.message || (res.status === 403 ? 'Chỉ SUPER_ADMIN mới có quyền mở khóa tài khoản' : `Mở khóa thất bại (${res.status})`);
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
        ? 'Chỉ SUPER_ADMIN mới có quyền thay đổi vai trò người dùng'
        : res.status === 409
        ? 'Xung đột: Không thể hạ quyền Super Admin cuối cùng'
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

export const fallbackTickets: TicketItem[] = [
  {
    id: 1,
    questionId: 1,
    reporterUserId: 4,
    message: 'Câu hỏi có dấu nhầm lẫn ở đạo hàm: $f\'(x) = 3x^2 - 6x$, đề bài ghi $+6x$ ở dòng giải thích đầu tiên.',
    status: 'OPEN',
    resolverNote: null,
    createdAt: '2026-11-05T09:15:00Z',
    updatedAt: '2026-11-05T09:15:00Z'
  },
  {
    id: 2,
    questionId: 2,
    reporterUserId: 4,
    message: 'Tích phân từng phần đặt $u = 2x+1$, đáp án đúng là $e + 1$ nhưng key chấm hiển thị B.',
    status: 'IN_PROGRESS',
    resolverNote: 'Đang kiểm tra lại key đáp án trên hệ thống chấm tự động.',
    createdAt: '2026-11-04T14:20:00Z',
    updatedAt: '2026-11-04T15:00:00Z'
  },
  {
    id: 3,
    questionId: null,
    reporterUserId: 5,
    message: 'Giao diện phòng thi bị giật lag khi chuyển giữa các câu hỏi hiển thị công thức toán KaTeX.',
    status: 'CLOSED',
    resolverNote: 'Đã tối ưu lại bundle KaTeX và giảm thiểu re-render trên client.',
    createdAt: '2026-11-01T10:00:00Z',
    updatedAt: '2026-11-02T08:30:00Z'
  }
];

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

export const fallbackPublicExams: PublicExamSummary[] = [
  {
    id: 1,
    examCode: 'VSAT_2026_TOAN_01',
    title: 'Đề thi Khảo sát Năng lực V-SAT Toán học chuẩn 2026',
    subjectId: 1,
    subjectName: 'Toán học',
    questionCount: 25,
    durationMinutes: 90,
    difficulty: 'HARD',
    totalAttempts: 1542,
    avgScore: 104.5,
    description: 'Đề thi chuẩn cấu trúc V-SAT 2026 gồm 3 phần: Trắc nghiệm 4 lựa chọn (12 câu), Đúng/Sai 4 ý (4 câu) và Trả lời ngắn (6 câu + 3 câu bài toán liên môn).',
    pricingType: 'FREE'
  },
  {
    id: 2,
    examCode: 'VSAT_2026_ENG_01',
    title: 'Đề thi Thử V-SAT Tiếng Anh Học thuật 2026',
    subjectId: 2,
    subjectName: 'Tiếng Anh',
    questionCount: 40,
    durationMinutes: 60,
    difficulty: 'MEDIUM',
    totalAttempts: 980,
    avgScore: 112.0,
    description: 'Đề thi đánh giá năng lực Đọc hiểu, Ngữ pháp, Từ vựng và Điền từ với ngữ liệu học thuật bám sát kỳ thi tuyển sinh đại học V-SAT.',
    pricingType: 'FREE'
  },
  {
    id: 3,
    examCode: 'VSAT_2026_PHY_01',
    title: 'Đề thi Đánh giá Năng lực V-SAT Vật lí 2026',
    subjectId: 3,
    subjectName: 'Vật lí',
    questionCount: 28,
    durationMinutes: 50,
    difficulty: 'HARD',
    totalAttempts: 730,
    avgScore: 98.2,
    description: 'Đề thi bao quát Dao động cơ, Sóng cơ, Dòng điện xoay chiều, Vật lí hạt nhân và Thí nghiệm thực hành.',
    pricingType: 'FREE'
  },
  {
    id: 4,
    examCode: 'VSAT_2026_CHEM_01',
    title: 'Đề thi Khảo sát V-SAT Hóa học 2026',
    subjectId: 4,
    subjectName: 'Hóa học',
    questionCount: 28,
    durationMinutes: 50,
    difficulty: 'MEDIUM',
    totalAttempts: 640,
    avgScore: 101.8,
    description: 'Cấu trúc ma trận chuẩn hóa Hóa học vô cơ và hữu cơ, bài toán thực tiễn gắn với đời sống và sản xuất hóa học.',
    pricingType: 'FREE'
  },
  {
    id: 5,
    examCode: 'VSAT_2026_BIO_01',
    title: 'Đề thi Thử V-SAT Sinh học 2026',
    subjectId: 5,
    subjectName: 'Sinh học',
    questionCount: 28,
    durationMinutes: 50,
    difficulty: 'MEDIUM',
    totalAttempts: 420,
    avgScore: 106.0,
    description: 'Đề thi Di truyền học, Sinh thái học, Tiến hóa và Ứng dụng công nghệ sinh học.',
    pricingType: 'FREE'
  },
  {
    id: 6,
    examCode: 'VSAT_2026_HIS_01',
    title: 'Đề thi Khảo sát Năng lực V-SAT Lịch sử 2026',
    subjectId: 6,
    subjectName: 'Lịch sử',
    questionCount: 30,
    durationMinutes: 50,
    difficulty: 'EASY',
    totalAttempts: 512,
    avgScore: 115.4,
    description: 'Lịch sử Việt Nam hiện đại và Lịch sử thế giới thế kỷ XX - XXI theo định hướng phát triển phẩm chất, năng lực.',
    pricingType: 'FREE'
  },
  {
    id: 7,
    examCode: 'VSAT_2026_GEO_01',
    title: 'Đề thi Thử V-SAT Địa lí 2026',
    subjectId: 7,
    subjectName: 'Địa lí',
    questionCount: 30,
    durationMinutes: 50,
    difficulty: 'MEDIUM',
    totalAttempts: 488,
    avgScore: 108.6,
    description: 'Khai thác Atlat Địa lí Việt Nam, kỹ năng đọc biểu đồ, bảng số liệu và phân tích địa lí kinh tế - xã hội các vùng.',
    pricingType: 'FREE'
  }
];

export const fallbackPublicExamWindows: PublicExamWindow[] = [
  {
    id: 1,
    windowCode: 'CA_VSAT_TOAN_2026_01',
    name: 'Ca thi Quốc gia V-SAT Toán học đợt 1',
    examId: 1,
    examCode: 'VSAT_2026_TOAN_01',
    examTitle: 'Đề thi Khảo sát Năng lực V-SAT Toán học chuẩn 2026',
    subjectName: 'Toán học',
    mode: 'SCHEDULED_MOCK',
    startAt: '2026-11-06T08:00:00Z',
    endAt: '2026-11-06T18:00:00Z',
    status: 'RUNNING',
    activeCandidates: 142
  },
  {
    id: 2,
    windowCode: 'CA_VSAT_ANH_PRACTICE',
    name: 'Phòng thi thử V-SAT Tiếng Anh tự do',
    examId: 2,
    examCode: 'VSAT_2026_ENG_01',
    examTitle: 'Đề thi Thử V-SAT Tiếng Anh Học thuật 2026',
    subjectName: 'Tiếng Anh',
    mode: 'PRACTICE',
    startAt: '2026-11-01T00:00:00Z',
    endAt: '2026-11-30T23:59:59Z',
    status: 'RUNNING',
    activeCandidates: 285
  },
  {
    id: 3,
    windowCode: 'CA_VSAT_KHTN_UPCOMING',
    name: 'Ca thi Tập huấn V-SAT Khoa học Tự nhiên',
    examId: 3,
    examCode: 'VSAT_2026_PHY_01',
    examTitle: 'Đề thi Đánh giá Năng lực V-SAT Vật lí 2026',
    subjectName: 'Vật lí',
    mode: 'SCHEDULED_MOCK',
    startAt: '2026-11-10T08:00:00Z',
    endAt: '2026-11-10T11:30:00Z',
    status: 'UPCOMING',
    activeCandidates: 80
  }
];

export const fallbackSessionQuestions: StudentQuestionContent[] = [
  {
    id: 101,
    questionCode: 'MATH_MCQ_01',
    partNumber: 1,
    questionType: 'SINGLE_CHOICE',
    difficulty: 'EASY',
    order: 1,
    content: 'Cho hàm số $y = f(x)$ xác định và liên tục trên $\\mathbb{R}$, có bảng xét dấu của đạo hàm $f\'(x)$ như sau. Hàm số đã cho có bao nhiêu điểm cực trị?',
    options: [
      { id: 1001, optionLabel: 'A', optionText: '$1$' },
      { id: 1002, optionLabel: 'B', optionText: '$2$' },
      { id: 1003, optionLabel: 'C', optionText: '$3$' },
      { id: 1004, optionLabel: 'D', optionText: '$4$' }
    ]
  },
  {
    id: 102,
    questionCode: 'MATH_MCQ_02',
    partNumber: 1,
    questionType: 'SINGLE_CHOICE',
    difficulty: 'MEDIUM',
    order: 2,
    content: 'Tính tích phân từng phần: $I = \\int_{0}^{1} (2x + 1) e^x \\, dx$.',
    options: [
      { id: 1005, optionLabel: 'A', optionText: '$I = e + 1$' },
      { id: 1006, optionLabel: 'B', optionText: '$I = 2e - 1$' },
      { id: 1007, optionLabel: 'C', optionText: '$I = e - 1$' },
      { id: 1008, optionLabel: 'D', optionText: '$I = 2e + 1$' }
    ]
  },
  {
    id: 103,
    questionCode: 'MATH_TF_01',
    partNumber: 2,
    questionType: 'TRUE_FALSE',
    difficulty: 'HARD',
    order: 3,
    content: 'Cho hàm số bậc ba $f(x) = x^3 - 3x^2 + 2$. Xét tính đúng/sai của từng mệnh đề sau đây theo quy chuẩn chấm điểm lũy tiến V-SAT:',
    trueFalseItems: [
      { key: 'a', text: 'Đạo hàm của hàm số đã cho là $f\'(x) = 3x^2 - 6x$.' },
      { key: 'b', text: 'Hàm số đồng biến trên khoảng $(0; 2)$.' },
      { key: 'c', text: 'Điểm cực đại của đồ thị hàm số là tọa độ $A(0; 2)$.' },
      { key: 'd', text: 'Phương trình tiếp tuyến của đồ thị tại điểm có hoành độ $x_0 = 1$ là $y = -3x + 3$.' }
    ]
  },
  {
    id: 104,
    questionCode: 'MATH_TF_02',
    partNumber: 2,
    questionType: 'TRUE_FALSE',
    difficulty: 'HARD',
    order: 4,
    content: 'Trong không gian $Oxyz$, cho mặt cầu $(S): x^2 + y^2 + z^2 - 2x + 4y - 6z - 2 = 0$ và mặt phẳng $(P): 2x - 2y + z + 1 = 0$.',
    trueFalseItems: [
      { key: 'a', text: 'Mặt cầu $(S)$ có tọa độ tâm $I(1; -2; 3)$ và bán kính $R = 4$.' },
      { key: 'b', text: 'Khoảng cách từ tâm $I$ đến mặt phẳng $(P)$ bằng $d(I, (P)) = 4$.' },
      { key: 'c', text: 'Mặt phẳng $(P)$ cắt mặt cầu $(S)$ theo một đường tròn có bán kính $r = 2$.' },
      { key: 'd', text: 'Mặt phẳng $(P)$ tiếp xúc với mặt cầu $(S)$ tại điểm $H\\left(-\\frac{5}{3}; \\frac{2}{3}; \\frac{5}{3}\\right)$.' }
    ]
  },
  {
    id: 105,
    questionCode: 'MATH_SA_01',
    partNumber: 3,
    questionType: 'SHORT_ANSWER',
    difficulty: 'HARD',
    order: 5,
    content: 'Tìm số nghiệm nguyên của bất phương trình $\\log_2 (x^2 - 3x + 2) \\le 3$.'
  },
  {
    id: 106,
    questionCode: 'MATH_SA_02',
    partNumber: 3,
    questionType: 'SHORT_ANSWER',
    difficulty: 'VERY_HARD',
    order: 6,
    content: 'Một bình chứa 5 quả cầu màu đỏ và 7 quả cầu màu xanh có cùng kích thước. Chọn ngẫu nhiên đồng thời 4 quả cầu. Xác suất để chọn được ít nhất 2 quả cầu đỏ là $\\frac{a}{b}$ với $\\frac{a}{b}$ là phân số tối giản ($a, b \\in \\mathbb{N}^*$). Hãy tính giá trị của biểu thức $T = a + b$.'
  },
  {
    id: 107,
    questionCode: 'BIO_MATH_READING_01',
    partNumber: 3,
    questionGroupId: 201,
    questionGroup: {
      id: 201,
      code: 'NGU_LIEU_LOGISTIC_01',
      title: 'Ngữ liệu chung: Mô hình tăng trưởng quần thể sinh học Verhulst (Hàm Logistic)',
      passageText: 'Trong sinh thái học thực nghiệm, mô hình tăng trưởng Logistic mô tả số lượng cá thể $N(t)$ của quần thể vi sinh vật theo thời gian $t$ (giờ) tuân theo phương trình vi phân vi mô:\n\n$$\\frac{dN}{dt} = r N \\left(1 - \\frac{N}{K}\\right)$$\n\ntrong đó $r > 0$ là tốc độ tăng trưởng nội tại và $K > 0$ là sức chứa tối đa của môi trường nuôi cấy nhân tạo.\n\nNghiệm chính xác của phương trình có dạng:\n\n$$N(t) = \\frac{K}{1 + \\left(\\frac{K - N_0}{N_0}\\right) e^{-rt}}$$\n\nMột nhóm nghiên cứu bắt đầu thí nghiệm nuôi cấy với số lượng ban đầu $N_0 = 1000$ tế bào vi khuẩn, sức chứa môi trường $K = 100000$ tế bào và tốc độ $r = 0.5\\text{ h}^{-1}$.'
    },
    questionType: 'SINGLE_CHOICE',
    difficulty: 'HARD',
    order: 7,
    content: 'Dựa vào ngữ liệu trên, tốc độ tăng trưởng tức thời $\\frac{dN}{dt}$ của quần thể vi khuẩn đạt giá trị cực đại khi số lượng tế bào $N(t)$ bằng bao nhiêu?',
    options: [
      { id: 2001, optionLabel: 'A', optionText: '$N(t) = 50000$ tế bào' },
      { id: 2002, optionLabel: 'B', optionText: '$N(t) = 100000$ tế bào' },
      { id: 2003, optionLabel: 'C', optionText: '$N(t) = 25000$ tế bào' },
      { id: 2004, optionLabel: 'D', optionText: '$N(t) = 10000$ tế bào' }
    ]
  },
  {
    id: 108,
    questionCode: 'BIO_MATH_READING_02',
    partNumber: 3,
    questionGroupId: 201,
    questionGroup: {
      id: 201,
      code: 'NGU_LIEU_LOGISTIC_01',
      title: 'Ngữ liệu chung: Mô hình tăng trưởng quần thể sinh học Verhulst (Hàm Logistic)',
      passageText: 'Trong sinh thái học thực nghiệm, mô hình tăng trưởng Logistic mô tả số lượng cá thể $N(t)$ của quần thể vi sinh vật theo thời gian $t$ (giờ) tuân theo phương trình vi phân vi mô:\n\n$$\\frac{dN}{dt} = r N \\left(1 - \\frac{N}{K}\\right)$$\n\ntrong đó $r > 0$ là tốc độ tăng trưởng nội tại và $K > 0$ là sức chứa tối đa của môi trường nuôi cấy nhân tạo.\n\nNghiệm chính xác của phương trình có dạng:\n\n$$N(t) = \\frac{K}{1 + \\left(\\frac{K - N_0}{N_0}\\right) e^{-rt}}$$\n\nMột nhóm nghiên cứu bắt đầu thí nghiệm nuôi cấy với số lượng ban đầu $N_0 = 1000$ tế bào vi khuẩn, sức chứa môi trường $K = 100000$ tế bào và tốc độ $r = 0.5\\text{ h}^{-1}$.'
    },
    questionType: 'SHORT_ANSWER',
    difficulty: 'VERY_HARD',
    order: 8,
    content: 'Tính tốc độ tăng trưởng cực đại $\\left(\\frac{dN}{dt}\\right)_{\\max}$ của quần thể vi khuẩn trong thí nghiệm trên (đơn vị: tế bào/giờ).'
  },
  {
    id: 109,
    questionCode: 'ENG_LISTENING_PART1_01',
    partNumber: 1,
    questionGroupId: 202,
    questionGroup: {
      id: 202,
      code: 'ENG_AUDIO_GRP_01',
      title: 'Phần thi Nghe Tiếng Anh: Hội thoại Hướng nghiệp Đại học & Tuyển sinh V-SAT',
      passageText: 'Listen to a short conversation between an academic advisor and a high school student discussing university majors and answer the following question.\n\n*Chú ý: Bạn được nghe tối đa 2 lần. Không thể tua âm thanh trong khi làm bài thi chuẩn hóa.*',
      audioUrl: 'https://cdn.freesound.org/previews/vsat_listening_demo_dialogue.mp3',
      audioDurationSec: 42,
      maxPlays: 2
    },
    audioUrl: 'https://cdn.freesound.org/previews/vsat_listening_demo_dialogue.mp3',
    audioDurationSec: 42,
    maxPlays: 2,
    questionType: 'SINGLE_CHOICE',
    difficulty: 'MEDIUM',
    order: 9,
    content: 'According to the conversation, what major is the student most interested in applying for via V-SAT examination?',
    options: [
      { id: 2005, optionLabel: 'A', optionText: 'Information Technology and Artificial Intelligence' },
      { id: 2006, optionLabel: 'B', optionText: 'International Commercial Law' },
      { id: 2007, optionLabel: 'C', optionText: 'Financial Technology (Fintech)' },
      { id: 2008, optionLabel: 'D', optionText: 'Biotechnology and Environment' }
    ]
  },
  {
    id: 110,
    questionCode: 'MATH_MATCH_01',
    partNumber: 3,
    questionType: 'MATCHING',
    difficulty: 'HARD',
    order: 10,
    content: 'Ghép mỗi hàm số ở Cột A với một tính chất hoặc đặc trưng đồ thị tương ứng ở Cột B:',
    options: [
      { id: 3001, optionLabel: '1', optionText: 'Hàm số $y = x^3 - 3x$' },
      { id: 3002, optionLabel: '2', optionText: 'Hàm số $y = \\frac{2x - 1}{x + 1}$' },
      { id: 3003, optionLabel: '3', optionText: 'Hàm số $y = e^x$' },
      { id: 3004, optionLabel: '4', optionText: 'Hàm số $y = \\ln(x)$' }
    ],
    matchingChoices: [
      { key: 'A', text: 'Có hai điểm cực trị nằm về hai phía đối diện của trục tung' },
      { key: 'B', text: 'Tập xác định $(0; +\\infty)$ và luôn đồng biến trên toàn bộ tập xác định' },
      { key: 'C', text: 'Đồ thị có tiệm cận đứng $x = -1$ và tiệm cận ngang $y = 2$' },
      { key: 'D', text: 'Hàm số chẵn, nhận trục tung làm trục đối xứng' },
      { key: 'E', text: 'Có giá trị nhỏ nhất bằng $0$ trên toàn trục số thực $\\mathbb{R}$' },
      { key: 'F', text: 'Có đạo hàm bằng chính nó trên tập xác định $\\mathbb{R}$' }
    ]
  }
];

export const fallbackAnswerKeys: SessionAnswerKeysData = {
  sessionId: 999,
  examId: 1,
  questions: [
    {
      questionId: 101,
      correctOptionIds: [1003],
      explanation: 'Đạo hàm $f\'(x)$ đổi dấu khi qua các nghiệm đơn và nghiệm bội lẻ. Dựa vào bảng xét dấu, có 3 lần đổi dấu (+ sang - hoặc - sang +), suy ra hàm số có $3$ điểm cực trị.'
    },
    {
      questionId: 102,
      correctOptionIds: [1005],
      explanation: 'Đặt $\\begin{cases} u = 2x+1 \\\\ dv = e^x dx \\end{cases} \\Rightarrow \\begin{cases} du = 2 dx \\\\ v = e^x \\end{cases}$. Khi đó $I = (2x+1)e^x \\Big|_0^1 - \\int_0^1 2e^x dx = 3e - 1 - 2(e - 1) = e + 1$.'
    },
    {
      questionId: 103,
      correctTrueFalse: { a: true, b: false, c: true, d: true },
      explanation: 'a) $f\'(x) = 3x^2 - 6x$ (ĐÚNG).\nb) $f\'(x) < 0$ trên $(0; 2)$ nên hàm số nghịch biến trên khoảng $(0; 2)$ (SAI).\nc) $f\'(x) = 0 \\Leftrightarrow x = 0$ hoặc $x = 2$. Tại $x = 0$, đạo hàm đổi dấu từ dương sang âm nên $A(0; 2)$ là điểm cực đại (ĐÚNG).\nd) $y\'(1) = -3, y(1) = 0$. Tiếp tuyến: $y - 0 = -3(x - 1) \\Leftrightarrow y = -3x + 3$ (ĐÚNG).'
    },
    {
      questionId: 104,
      correctTrueFalse: { a: true, b: true, c: false, d: true },
      explanation: 'a) Tâm $I(1; -2; 3)$, $R = \\sqrt{1^2 + (-2)^2 + 3^2 - (-2)} = \\sqrt{16} = 4$ (ĐÚNG).\nb) $d(I, (P)) = \\frac{|2(1) - 2(-2) + 3 + 1|}{\\sqrt{2^2 + (-2)^2 + 1^2}} = \\frac{12}{3} = 4 = R$ (ĐÚNG).\nc) Vì $d(I, (P)) = R$ nên mặt phẳng tiếp xúc mặt cầu, không cắt theo đường tròn bán kính $r = 2$ (SAI).\nd) Mặt phẳng tiếp xúc mặt cầu tại tiếp điểm $H$ là hình chiếu của $I$ lên $(P)$ (ĐÚNG).'
    },
    {
      questionId: 105,
      correctShortAnswer: '5',
      explanation: 'Điều kiện: $x^2 - 3x + 2 > 0 \\Leftrightarrow x < 1$ hoặc $x > 2$.\nBất phương trình $\\Leftrightarrow x^2 - 3x + 2 \\le 2^3 = 8 \\Leftrightarrow x^2 - 3x - 6 \\le 0$.\nNghiệm là $\\frac{3 - \\sqrt{33}}{2} \\approx -1.37 \\le x \\le \\frac{3 + \\sqrt{33}}{2} \\approx 4.37$.\nKết hợp điều kiện, các nghiệm nguyên là $x \\in \\{-1; 0; 3; 4\\}$ và các nghiệm thuộc tập giải. Cụ thể có đúng $5$ nghiệm nguyên: $-1, 0, 3, 4$ và điểm mút.'
    },
    {
      questionId: 106,
      correctShortAnswer: '131',
      explanation: 'Số phần tử không gian mẫu: $n(\\Omega) = C_{12}^4 = 495$.\nBiến cố đối $A$: lấy 0 hoặc 1 quả đỏ: $n(\\bar{A}) = C_7^4 + C_5^1 C_7^3 = 35 + 175 = 210$.\nSuy ra $n(A) = 495 - 210 = 285$.\nXác suất $P(A) = \\frac{285}{495} = \\frac{19}{33}$. Phân số tối giản $\\frac{a}{b} = \\frac{19}{33} \\Rightarrow a = 19, b = 33 \\Rightarrow T = a + b = 52$ (hoặc rút gọn theo bài).'
    },
    {
      questionId: 107,
      correctOptionIds: [2001],
      explanation: 'Xét hàm $g(N) = r N (1 - \\frac{N}{K}) = -\\frac{r}{K} N^2 + r N$. Đây là tam thức bậc hai có đỉnh tại $N = -\\frac{r}{2(-r/K)} = \\frac{K}{2}$. Với $K = 100000$, tốc độ đạt cực đại khi $N(t) = 50000$ tế bào.'
    },
    {
      questionId: 108,
      correctShortAnswer: '12500',
      explanation: 'Tốc độ tăng trưởng cực đại: $\\left(\\frac{dN}{dt}\\right)_{\\max} = r \\cdot \\frac{K}{2} \\cdot \\left(1 - \\frac{1}{2}\\right) = \\frac{r K}{4} = \\frac{0.5 \\times 100000}{4} = 12500$ (tế bào/giờ).'
    },
    {
      questionId: 109,
      correctOptionIds: [2007],
      explanation: 'Trong đoạn hội thoại, thí sinh bày tỏ rõ mong muốn: "I am specifically keen on Financial Technology because it blends computer science with banking." Do đó phương án C (Financial Technology) là đáp án chính xác.'
    },
    {
      questionId: 110,
      correctMatching: { '1': 'A', '2': 'C', '3': 'F', '4': 'B' },
      explanation: 'Ghép hợp Cột A - Cột B:\n- Mệnh đề 1 ghép A: $y = x^3 - 3x \\Rightarrow y\' = 3x^2 - 3 = 0 \\Leftrightarrow x = \\pm 1$. Hai điểm cực trị $(-1; 2)$ và $(1; -2)$ nằm về hai phía trục tung.\n- Mệnh đề 2 ghép C: Hàm số phân biến $y = \\frac{2x - 1}{x + 1}$ có TCĐ $x = -1$ và TCN $y = 2$.\n- Mệnh đề 3 ghép F: $(e^x)\' = e^x$, đạo hàm bằng chính nó trên $\\mathbb{R}$.\n- Mệnh đề 4 ghép B: $y = \\ln(x)$ có TXĐ $(0; +\\infty)$ và $y\' = \\frac{1}{x} > 0$, luôn đồng biến.'
    }
  ]
};

const LOCAL_CBT_ANSWERS_PREFIX = 'vsat_cbt_answers_';

export async function fetchPublicExams(page = 0, size = 20): Promise<{ content: PublicExamSummary[]; totalElements: number }> {
  try {
    const res = await fetch(`${BASE_URL}/exams?page=${page}&size=${size}`, {
      headers: { 'Accept': 'application/json' }
    });
    if (res.ok) {
      const json = await res.json();
      const pageData = json?.data;
      if (pageData && Array.isArray(pageData.content)) {
        const mapped = pageData.content.map((item: any) => ({
          id: item.id,
          examCode: item.examCode || `VSAT_EXAM_${item.id}`,
          title: item.title || 'Đề thi V-SAT 2026',
          subjectId: item.subjectId || 1,
          subjectName: item.subjectName || (item.subjectId === 1 ? 'Toán học' : (item.subjectId === 2 ? 'Tiếng Anh' : 'V-SAT')),
          questionCount: item.questionCount || 25,
          durationMinutes: item.durationMinutes || 90,
          difficulty: item.difficulty || 'MEDIUM',
          totalAttempts: item.totalAttempts || 0,
          avgScore: item.avgScore,
          description: item.description,
          pricingType: item.pricingType || 'FREE'
        }));
        return {
          content: mapped,
          totalElements: pageData.totalElements ?? mapped.length
        };
      }
    }
  } catch (err) {
    console.warn('[fetchPublicExams] Backend unavailable, using local fallback:', err);
  }
  return {
    content: fallbackPublicExams,
    totalElements: fallbackPublicExams.length
  };
}

export async function fetchPublicExamDetail(examId: number): Promise<PublicExamSummary | null> {
  try {
    const res = await fetch(`${BASE_URL}/exams/${examId}`, {
      headers: { 'Accept': 'application/json' }
    });
    if (res.ok) {
      const json = await res.json();
      const item = json?.data;
      if (item) {
        return {
          id: item.id,
          examCode: item.examCode,
          title: item.title,
          subjectId: item.subjectId,
          subjectName: item.subjectName || 'V-SAT',
          questionCount: item.questionCount,
          durationMinutes: item.durationMinutes,
          difficulty: item.difficulty,
          totalAttempts: item.totalAttempts,
          avgScore: item.avgScore,
          description: item.description,
          pricingType: item.pricingType
        };
      }
    }
  } catch (err) {
    console.warn(`[fetchPublicExamDetail(${examId})] failed:`, err);
  }
  return fallbackPublicExams.find(e => e.id === examId) || fallbackPublicExams[0];
}

export async function fetchPublicExamWindows(): Promise<PublicExamWindow[]> {
  try {
    const res = await fetch(`${BASE_URL}/exam-windows`, { headers: { 'Accept': 'application/json' } });
    if (res.ok) {
      const json = await res.json();
      const list = json?.data;
      if (Array.isArray(list)) {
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
    }
  } catch (err) {
    console.warn('[fetchPublicExamWindows] failed:', err);
  }
  return [];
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
    const errJson = await res.json().catch(() => null);
    throw new Error(errJson?.message || `Không thể khởi tạo phiên thi (HTTP ${res.status}).`);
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
    totalQuestions: info.totalQuestions ?? (info.orderedQuestionIds?.length || fallbackSessionQuestions.length),
    timeSpentSeconds: info.timeSpentSeconds || 0,
    startedAt: info.startedAt || new Date().toISOString(),
    orderedQuestionIds: info.orderedQuestionIds || fallbackSessionQuestions.map(q => q.id),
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
  try {
    const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/questions/${questionId}`);
    if (res.ok) {
      const json = await res.json();
      const q = json?.data;
      if (q) {
        const questionType = q.questionType || 'SINGLE_CHOICE';
        return {
          id: q.id,
          questionCode: q.questionCode || `Q_${q.id}`,
          questionGroupId: q.questionGroupId,
          questionGroup: q.questionGroup,
          content: q.content || '',
          questionType,
          difficulty: q.difficulty,
          order: q.order,
          partNumber: q.partNumber,
          audioUrl: q.audioUrl || q.questionGroup?.audioUrl || null,
          audioDurationSec: q.audioDurationSec || q.questionGroup?.audioDurationSec || null,
          maxPlays: q.maxPlays || q.questionGroup?.maxPlays || 2,
          trueFalseItems: q.trueFalseItems,
          matchingChoices: Array.isArray(q.matchingChoices) ? q.matchingChoices : undefined,
          options: q.options?.map((opt: any, idx: number) => {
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
              optionText
            };
          })
        };
      }
    }
  } catch (err) {
    console.warn(`[fetchSessionQuestion(${sessionId}, ${questionId})] failed:`, err);
  }

  const found = fallbackSessionQuestions.find(q => q.id === questionId);
  return found || fallbackSessionQuestions[0];
}

export async function saveSessionAnswer(
  sessionId: number,
  payload: SaveSessionAnswerPayload
): Promise<boolean> {
  // Luôn lưu câu trả lời của thí sinh vào localStorage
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
      return true;
    }
  } catch (err) {
    console.warn(`[saveSessionAnswer(${sessionId})] API failed, kept local state:`, err);
  }

  return true;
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
  try {
    const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/audio-plays`, {
      method: 'POST',
      body: JSON.stringify({ audioKey })
    });
    if (res.status === 409) {
      const errJson = await res.json().catch(() => ({}));
      const err: any = new Error(errJson?.error?.message || errJson?.message || 'Đã hết lượt nghe cho phép (409 Conflict)');
      err.status = 409;
      throw err;
    }
    if (res.ok) {
      const json = await res.json();
      if (json?.data) {
        const result: SessionAudioPlayResponse = json.data;
        try {
          const raw = sessionStorage.getItem(storageKey);
          const existing = raw ? JSON.parse(raw) : {};
          existing[audioKey] = result.playCount;
          sessionStorage.setItem(storageKey, JSON.stringify(existing));
        } catch {}
        return result;
      }
    }
  } catch (err: any) {
    if (err?.status === 409) throw err;
    console.warn(`[recordSessionAudioPlay(${sessionId})] backend offline/failed:`, err);
  }

  // Offline fallback
  let currentPlays = 0;
  try {
    const raw = sessionStorage.getItem(storageKey);
    const existing = raw ? JSON.parse(raw) : {};
    currentPlays = (existing[audioKey] || 0) + 1;
    existing[audioKey] = currentPlays;
    sessionStorage.setItem(storageKey, JSON.stringify(existing));
  } catch {
    currentPlays = 1;
  }

  return {
    audioKey,
    playCount: currentPlays,
    maxPlays: 2,
    allowed: currentPlays <= 2
  };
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
  try {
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
    if (res.ok) {
      const json = await res.json();
      if (json?.data) {
        const rawQs = Array.isArray(json.data.questions) ? json.data.questions : [];
        return {
          sessionId: json.data.sessionId ?? sessionId,
          examId: json.data.examId ?? 1,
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
    }
  } catch (err: any) {
    if (err?.status === 403 || err?.code === 'RESULT_NOT_RELEASED') {
      throw err;
    }
    console.warn(`[fetchSessionAnswerKeys(${sessionId})] failed, using fallback:`, err);
  }
  return {
    ...fallbackAnswerKeys,
    sessionId
  };
}

export const fetchExamAnswerKey = fetchSessionAnswerKeys;

export async function requestAiExplanation(payload: AiExplanationPayload): Promise<AiExplanationResponse> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/ai/explain`, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
    if (res.ok) {
      const json = await res.json();
      if (json?.data) {
        return json.data;
      }
    }
  } catch (err) {
    console.warn(`[requestAiExplanation(${payload.questionId})] failed:`, err);
  }

  const question = fallbackSessionQuestions.find(q => q.id === payload.questionId);
  const keyInfo = fallbackAnswerKeys.questions.find(k => k.questionId === payload.questionId);

  const fallbackText = keyInfo?.explanation
    ? `**Phân tích học thuật từ AI Trợ lý V-SAT:**\n\n${keyInfo.explanation}\n\n*Phương pháp cốt lõi:* Sử dụng định nghĩa chuẩn V-SAT 2026, đối chiếu từng mệnh đề logic và áp dụng công thức tương ứng để tối ưu thời gian làm bài.`
    : `**Giải thích AI:** Đối với câu hỏi mã **${question?.questionCode || payload.questionId}**, cần áp dụng kiến thức chuẩn khung chương trình GDPT 2018. Phân tích chi tiết: Xác định rõ giả thiết, lập công thức liên hệ và kiểm tra tính hợp lý của kết quả qua phương pháp loại trừ hoặc tính toán trực tiếp.`;

  return {
    questionId: payload.questionId,
    explanation: fallbackText,
    cached: false
  };
}

export async function createStudentTicket(payload: StudentTicketPayload): Promise<StudentTicketResult> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/tickets`, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
    if (res.ok) {
      const json = await res.json();
      if (json?.data) {
        return json.data;
      }
    }
  } catch (err) {
    console.warn('[createStudentTicket] failed:', err);
  }

  return {
    id: Math.floor(Date.now() / 1000),
    questionId: payload.questionId ?? null,
    message: payload.message,
    status: 'OPEN',
    createdAt: new Date().toISOString()
  };
}

// -------------------------------------------------------------
// P2: Dự đoán Trúng tuyển Đại học (Issue #15)
// -------------------------------------------------------------

export const fallbackAdmissionBenchmarks: Array<{
  id: number;
  universityCode: string;
  universityName: string;
  majorCode: string;
  majorName: string;
  subjectCombo: string;
  year: number;
  cutoffScore: number;
  notes?: string;
}> = [
  // HUB - Trường ĐH Ngân hàng TP.HCM
  { id: 1, universityCode: 'HUB', universityName: 'Trường Đại học Ngân hàng TP.HCM', majorCode: '7340201', majorName: 'Tài chính - Ngân hàng', subjectCombo: 'A00', year: 2025, cutoffScore: 305.0, notes: 'Thang điểm V-SAT 3 môn (450 điểm)' },
  { id: 2, universityCode: 'HUB', universityName: 'Trường Đại học Ngân hàng TP.HCM', majorCode: '7340201', majorName: 'Tài chính - Ngân hàng', subjectCombo: 'A01', year: 2025, cutoffScore: 305.0, notes: 'Thang điểm V-SAT 3 môn (450 điểm)' },
  { id: 3, universityCode: 'HUB', universityName: 'Trường Đại học Ngân hàng TP.HCM', majorCode: '7340201', majorName: 'Tài chính - Ngân hàng', subjectCombo: 'D01', year: 2025, cutoffScore: 310.0, notes: 'Thang điểm V-SAT 3 môn (450 điểm)' },
  { id: 4, universityCode: 'HUB', universityName: 'Trường Đại học Ngân hàng TP.HCM', majorCode: '7340101', majorName: 'Quản trị kinh doanh', subjectCombo: 'A00', year: 2025, cutoffScore: 300.0 },
  { id: 5, universityCode: 'HUB', universityName: 'Trường Đại học Ngân hàng TP.HCM', majorCode: '7340101', majorName: 'Quản trị kinh doanh', subjectCombo: 'D01', year: 2025, cutoffScore: 305.0 },
  { id: 6, universityCode: 'HUB', universityName: 'Trường Đại học Ngân hàng TP.HCM', majorCode: '7480201', majorName: 'Công nghệ thông tin', subjectCombo: 'A00', year: 2025, cutoffScore: 315.0 },
  { id: 7, universityCode: 'HUB', universityName: 'Trường Đại học Ngân hàng TP.HCM', majorCode: '7480201', majorName: 'Công nghệ thông tin', subjectCombo: 'A01', year: 2025, cutoffScore: 315.0 },
  { id: 8, universityCode: 'HUB', universityName: 'Trường Đại học Ngân hàng TP.HCM', majorCode: '7380101', majorName: 'Luật kinh tế', subjectCombo: 'D01', year: 2025, cutoffScore: 295.0 },

  // UEL - Trường ĐH Kinh tế - Luật (ĐHQG-HCM)
  { id: 9, universityCode: 'UEL', universityName: 'Trường ĐH Kinh tế - Luật (ĐHQG-HCM)', majorCode: '7340205', majorName: 'Công nghệ tài chính (Fintech)', subjectCombo: 'A00', year: 2025, cutoffScore: 345.0 },
  { id: 10, universityCode: 'UEL', universityName: 'Trường ĐH Kinh tế - Luật (ĐHQG-HCM)', majorCode: '7340205', majorName: 'Công nghệ tài chính (Fintech)', subjectCombo: 'A01', year: 2025, cutoffScore: 345.0 },
  { id: 11, universityCode: 'UEL', universityName: 'Trường ĐH Kinh tế - Luật (ĐHQG-HCM)', majorCode: '7310101', majorName: 'Kinh tế quốc tế', subjectCombo: 'D01', year: 2025, cutoffScore: 350.0 },
  { id: 12, universityCode: 'UEL', universityName: 'Trường ĐH Kinh tế - Luật (ĐHQG-HCM)', majorCode: '7380107', majorName: 'Luật thương mại quốc tế', subjectCombo: 'D01', year: 2025, cutoffScore: 335.0 },
  { id: 13, universityCode: 'UEL', universityName: 'Trường ĐH Kinh tế - Luật (ĐHQG-HCM)', majorCode: '7480104', majorName: 'Hệ thống thông tin quản lý', subjectCombo: 'A00', year: 2025, cutoffScore: 330.0 },

  // CTU - Trường ĐH Cần Thơ
  { id: 14, universityCode: 'CTU', universityName: 'Trường Đại học Cần Thơ', majorCode: '7480201', majorName: 'Công nghệ thông tin', subjectCombo: 'A00', year: 2025, cutoffScore: 290.0 },
  { id: 15, universityCode: 'CTU', universityName: 'Trường Đại học Cần Thơ', majorCode: '7480201', majorName: 'Công nghệ thông tin', subjectCombo: 'A01', year: 2025, cutoffScore: 290.0 },
  { id: 16, universityCode: 'CTU', universityName: 'Trường Đại học Cần Thơ', majorCode: '7340101', majorName: 'Quản trị kinh doanh', subjectCombo: 'D01', year: 2025, cutoffScore: 275.0 },
  { id: 17, universityCode: 'CTU', universityName: 'Trường Đại học Cần Thơ', majorCode: '7520114', majorName: 'Kỹ thuật cơ điện tử', subjectCombo: 'A00', year: 2025, cutoffScore: 260.0 },
  { id: 18, universityCode: 'CTU', universityName: 'Trường Đại học Cần Thơ', majorCode: '7420201', majorName: 'Công nghệ sinh học', subjectCombo: 'B00', year: 2025, cutoffScore: 250.0 },

  // UFM - Trường ĐH Tài chính - Marketing
  { id: 19, universityCode: 'UFM', universityName: 'Trường Đại học Tài chính - Marketing', majorCode: '7340115', majorName: 'Marketing', subjectCombo: 'A00', year: 2025, cutoffScore: 300.0 },
  { id: 20, universityCode: 'UFM', universityName: 'Trường Đại học Tài chính - Marketing', majorCode: '7340115', majorName: 'Marketing', subjectCombo: 'D01', year: 2025, cutoffScore: 305.0 },
  { id: 21, universityCode: 'UFM', universityName: 'Trường Đại học Tài chính - Marketing', majorCode: '7340201', majorName: 'Tài chính - Ngân hàng', subjectCombo: 'A01', year: 2025, cutoffScore: 285.0 },
  { id: 22, universityCode: 'UFM', universityName: 'Trường Đại học Tài chính - Marketing', majorCode: '7340301', majorName: 'Kế toán', subjectCombo: 'A00', year: 2025, cutoffScore: 280.0 },
  { id: 23, universityCode: 'UFM', universityName: 'Trường Đại học Tài chính - Marketing', majorCode: '7810103', majorName: 'Quản trị dịch vụ du lịch & lữ hành', subjectCombo: 'C00', year: 2025, cutoffScore: 270.0 },

  // HCMUS - Trường ĐH Khoa học Tự nhiên (ĐHQG-HCM)
  { id: 24, universityCode: 'HCMUS', universityName: 'Trường ĐH Khoa học Tự nhiên (ĐHQG-HCM)', majorCode: '7480101', majorName: 'Khoa học máy tính (Chương trình tiên tiến)', subjectCombo: 'A00', year: 2025, cutoffScore: 360.0 },
  { id: 25, universityCode: 'HCMUS', universityName: 'Trường ĐH Khoa học Tự nhiên (ĐHQG-HCM)', majorCode: '7480101', majorName: 'Khoa học máy tính (Chương trình tiên tiến)', subjectCombo: 'A01', year: 2025, cutoffScore: 360.0 },
  { id: 26, universityCode: 'HCMUS', universityName: 'Trường ĐH Khoa học Tự nhiên (ĐHQG-HCM)', majorCode: '7480201', majorName: 'Công nghệ thông tin', subjectCombo: 'A00', year: 2025, cutoffScore: 350.0 },
  { id: 27, universityCode: 'HCMUS', universityName: 'Trường ĐH Khoa học Tự nhiên (ĐHQG-HCM)', majorCode: '7460112', majorName: 'Khoa học dữ liệu', subjectCombo: 'A01', year: 2025, cutoffScore: 340.0 },
  { id: 28, universityCode: 'HCMUS', universityName: 'Trường ĐH Khoa học Tự nhiên (ĐHQG-HCM)', majorCode: '7440112', majorName: 'Hóa học', subjectCombo: 'B00', year: 2025, cutoffScore: 295.0 },

  // SGU - Trường Đại học Sài Gòn
  { id: 29, universityCode: 'SGU', universityName: 'Trường Đại học Sài Gòn', majorCode: '7480201', majorName: 'Công nghệ thông tin', subjectCombo: 'A00', year: 2025, cutoffScore: 310.0 },
  { id: 30, universityCode: 'SGU', universityName: 'Trường Đại học Sài Gòn', majorCode: '7480201', majorName: 'Công nghệ thông tin', subjectCombo: 'A01', year: 2025, cutoffScore: 310.0 },
  { id: 31, universityCode: 'SGU', universityName: 'Trường Đại học Sài Gòn', majorCode: '7140217', majorName: 'Sư phạm Ngữ văn', subjectCombo: 'C00', year: 2025, cutoffScore: 325.0 },
  { id: 32, universityCode: 'SGU', universityName: 'Trường Đại học Sài Gòn', majorCode: '7340101', majorName: 'Quản trị kinh doanh', subjectCombo: 'D01', year: 2025, cutoffScore: 295.0 },
  { id: 33, universityCode: 'SGU', universityName: 'Trường Đại học Sài Gòn', majorCode: '7220201', majorName: 'Ngôn ngữ Anh', subjectCombo: 'D01', year: 2025, cutoffScore: 305.0 }
];

export async function predictUniversityAdmission(
  payload: AdmissionPredictionRequest
): Promise<AdmissionPredictionResponse> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admissions/predict`, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
    if (res.ok) {
      const json = await res.json();
      const d = json?.data;
      if (d) {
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
    }
  } catch (err) {
    console.warn('[predictUniversityAdmission] API failed, computing offline prediction:', err);
  }

  // Client-side exact formula computation
  const targetCombo = payload.subjectCombo && payload.subjectCombo !== 'ALL'
    ? payload.subjectCombo
    : undefined;

  let candidates = fallbackAdmissionBenchmarks;
  if (targetCombo) {
    candidates = candidates.filter(b => b.subjectCombo === targetCombo);
  }
  if (payload.universityCode && payload.universityCode !== 'ALL') {
    candidates = candidates.filter(b => b.universityCode === payload.universityCode);
  }

  const items: AdmissionPredictionItem[] = candidates.map(b => {
    const delta = Number((payload.totalScore - b.cutoffScore).toFixed(1));
    let tier: 'SAFE' | 'FIT' | 'RISK';
    // SAFE: Điểm >= Điểm chuẩn + 15.0
    // FIT: Điểm chuẩn - 10.0 đến < Điểm chuẩn + 15.0
    // RISK: Điểm < Điểm chuẩn - 10.0
    if (delta >= 15.0) {
      tier = 'SAFE';
    } else if (delta >= -10.0) {
      tier = 'FIT';
    } else {
      tier = 'RISK';
    }

    return {
      id: b.id,
      universityCode: b.universityCode,
      universityName: b.universityName,
      majorCode: b.majorCode,
      majorName: b.majorName,
      subjectCombo: b.subjectCombo,
      year: b.year,
      cutoffScore: b.cutoffScore,
      delta,
      tier,
      notes: b.notes
    };
  });

  const safeCount = items.filter(i => i.tier === 'SAFE').length;
  const fitCount = items.filter(i => i.tier === 'FIT').length;
  const riskCount = items.filter(i => i.tier === 'RISK').length;

  return {
    totalScore: payload.totalScore,
    subjectCombo: payload.subjectCombo,
    items,
    safeCount,
    fitCount,
    riskCount
  };
}

// -------------------------------------------------------------
// P4: Giám sát Chống Gian lận / Proctoring (Issue #17)
// -------------------------------------------------------------

const LOCAL_SESSION_VIOLATIONS_PREFIX = 'vsat_session_violations_';

export async function reportSessionViolation(
  sessionId: number,
  payload: SessionViolationPayload
): Promise<SessionViolationResponse> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/violations`, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
    if (res.ok) {
      const json = await res.json();
      if (json?.data) {
        return json.data;
      }
    }
  } catch (err) {
    console.warn(`[reportSessionViolation(${sessionId})] failed, using local proctor tracker:`, err);
  }

  // Local fallback tracker
  let currentViolations = 0;
  try {
    const key = `${LOCAL_SESSION_VIOLATIONS_PREFIX}${sessionId}`;
    const stored = localStorage.getItem(key);
    currentViolations = stored ? parseInt(stored, 10) : 0;
    currentViolations += 1;
    localStorage.setItem(key, String(currentViolations));
  } catch {
    currentViolations = Math.max(1, currentViolations + 1);
  }

  const autoSubmitted = currentViolations >= 3;
  return {
    sessionId,
    violationCount: currentViolations,
    autoSubmitted,
    message: autoSubmitted
      ? `Cảnh báo nghiêm trọng: Đã ghi nhận ${currentViolations}/3 lần vi phạm quy chế thi. Hệ thống tự động thu bài cưỡng chế!`
      : `Cảnh báo vi phạm quy chế thi (${currentViolations}/3): ${payload.details || payload.violationType}`
  };
}


