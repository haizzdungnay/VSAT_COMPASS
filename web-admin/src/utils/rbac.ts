export type BackendRole = 'SUPER_ADMIN' | 'CONTENT_ADMIN' | 'COLLABORATOR' | 'STUDENT';

export type AdminTabKey =
  | 'dashboard'
  | 'exams'
  | 'create-exam'
  | 'blueprints'
  | 'schedules'
  | 'sessions'
  | 'question-bank'
  | 'review-queue'
  | 'import-questions'
  | 'packages'
  | 'transactions'
  | 'users'
  | 'tickets'
  | 'audit-logs'
  | 'settings';

const ROLE_ALLOWED_TABS: Record<BackendRole, ReadonlySet<AdminTabKey>> = {
  SUPER_ADMIN: new Set<AdminTabKey>([
    'dashboard',
    'exams',
    'create-exam',
    'blueprints',
    'schedules',
    'sessions',
    'question-bank',
    'review-queue',
    'import-questions',
    'packages',
    'transactions',
    'users',
    'tickets',
    'audit-logs',
    'settings'
  ]),
  CONTENT_ADMIN: new Set<AdminTabKey>([
    'dashboard',
    'exams',
    'create-exam',
    'blueprints',
    'schedules',
    'sessions',
    'question-bank',
    'review-queue',
    'import-questions',
    'packages',
    'tickets',
    'settings'
  ]),
  COLLABORATOR: new Set<AdminTabKey>([
    'question-bank',
    'settings'
  ]),
  STUDENT: new Set<AdminTabKey>([])
};

export function normalizeBackendRole(role?: string | null): BackendRole {
  const upper = String(role || '').toUpperCase();
  if (upper === 'SUPER_ADMIN') return 'SUPER_ADMIN';
  if (upper === 'CONTENT_ADMIN') return 'CONTENT_ADMIN';
  if (upper === 'COLLABORATOR') return 'COLLABORATOR';
  return 'STUDENT';
}

export function canAccessAdminTab(backendRole: string | null | undefined, tab: AdminTabKey): boolean {
  const normalized = normalizeBackendRole(backendRole);
  return ROLE_ALLOWED_TABS[normalized].has(tab);
}

export function getDefaultHomeForRole(backendRole?: string | null): string {
  const normalized = normalizeBackendRole(backendRole);
  if (normalized === 'SUPER_ADMIN' || normalized === 'CONTENT_ADMIN') {
    return '/admin/exams';
  }
  if (normalized === 'COLLABORATOR') {
    return '/admin/question-bank';
  }
  return '/student/lobby';
}

export function isSuperAdminRole(backendRole?: string | null): boolean {
  return normalizeBackendRole(backendRole) === 'SUPER_ADMIN';
}

const PUBLIC_AUTH_REDIRECT_EXCLUSIONS = new Set<string>([
  '/',
  '/login',
  '/register',
  '/forgot-password',
  '/reset-password'
]);

/**
 * Validates post-login redirect targets to block protocol-relative (`//evil.com`),
 * external schemes (`https://...`), and cross-role routes (`/admin/*` vs `/student/*`).
 */
export function isSafeInternalRedirectPath(
  rawPath: string | null | undefined,
  webRole: 'ADMIN' | 'STUDENT'
): boolean {
  if (!rawPath || typeof rawPath !== 'string') return false;
  if (
    !rawPath.startsWith('/') ||
    rawPath.startsWith('//') ||
    rawPath.includes('\\') ||
    rawPath.includes('://')
  ) {
    return false;
  }
  const pathname = rawPath.split(/[?#]/)[0];
  if (PUBLIC_AUTH_REDIRECT_EXCLUSIONS.has(pathname)) {
    return false;
  }
  if (webRole === 'ADMIN') {
    return pathname !== '/student' && !pathname.startsWith('/student/');
  }
  return pathname !== '/admin' && !pathname.startsWith('/admin/');
}
