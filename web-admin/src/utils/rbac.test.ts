import { describe, expect, it } from 'vitest';
import { mapBackendRoleToWebRole } from '../services/api/session';
import {
  canAccessAdminTab,
  getDefaultHomeForRole,
  isSafeInternalRedirectPath,
  isSuperAdminRole,
  normalizeBackendRole,
  type AdminTabKey,
  type BackendRole
} from './rbac';

const ALL_ADMIN_TABS: readonly AdminTabKey[] = [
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
];

describe('RBAC security & permission utilities', () => {
  describe('isSafeInternalRedirectPath (open-redirect & cross-role protection)', () => {
    it('rejects null, undefined, empty, and non-slash-prefixed targets', () => {
      expect(isSafeInternalRedirectPath(null, 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath(undefined, 'ADMIN')).toBe(false);
      expect(isSafeInternalRedirectPath('', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('student/lobby', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('admin/exams', 'ADMIN')).toBe(false);
    });

    it('rejects protocol-relative URLs, external schemes, and javascript: payloads', () => {
      expect(isSafeInternalRedirectPath('//evil.com', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('//evil.com/student/lobby', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('https://evil.com', 'ADMIN')).toBe(false);
      expect(isSafeInternalRedirectPath('http://evil.com/admin/exams', 'ADMIN')).toBe(false);
      expect(isSafeInternalRedirectPath('/https://evil.com', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('javascript:alert(1)', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('javascript://%0aalert(1)', 'ADMIN')).toBe(false);
    });

    it('rejects backslash open-redirect tricks in all positions', () => {
      expect(isSafeInternalRedirectPath('\\\\evil.com', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('/\\evil.com', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('/\\evil.com/path', 'ADMIN')).toBe(false);
      expect(isSafeInternalRedirectPath('/student\\..\\admin', 'STUDENT')).toBe(false);
    });

    it('rejects public auth routes including query/hash variants to prevent redirect loops', () => {
      expect(isSafeInternalRedirectPath('/', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('/login', 'ADMIN')).toBe(false);
      expect(isSafeInternalRedirectPath('/login?next=/admin/exams', 'ADMIN')).toBe(false);
      expect(isSafeInternalRedirectPath('/register', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('/forgot-password', 'STUDENT')).toBe(false);
      expect(isSafeInternalRedirectPath('/reset-password?token=abc', 'STUDENT')).toBe(false);
    });

    it('rejects cross-role redirects for STUDENT and CONTENT_ADMIN/ADMIN roles', () => {
      const studentWebRole = mapBackendRoleToWebRole('STUDENT');
      const contentAdminWebRole = mapBackendRoleToWebRole('CONTENT_ADMIN');

      expect(isSafeInternalRedirectPath('/admin', studentWebRole)).toBe(false);
      expect(isSafeInternalRedirectPath('/admin/exams', studentWebRole)).toBe(false);
      expect(isSafeInternalRedirectPath('/admin?tab=users', studentWebRole)).toBe(false);
      expect(isSafeInternalRedirectPath('/admin#top', studentWebRole)).toBe(false);

      expect(isSafeInternalRedirectPath('/student', contentAdminWebRole)).toBe(false);
      expect(isSafeInternalRedirectPath('/student/lobby', contentAdminWebRole)).toBe(false);
      expect(isSafeInternalRedirectPath('/student?examId=1', contentAdminWebRole)).toBe(false);
      expect(isSafeInternalRedirectPath('/student#scores', contentAdminWebRole)).toBe(false);
    });

    it('accepts valid role-appropriate internal routes with query params and fragments', () => {
      expect(isSafeInternalRedirectPath('/student/lobby', 'STUDENT')).toBe(true);
      expect(isSafeInternalRedirectPath('/student/sessions/42/result?filter=wrong', 'STUDENT')).toBe(
        true
      );
      expect(isSafeInternalRedirectPath('/student/admission#top', 'STUDENT')).toBe(true);
      expect(isSafeInternalRedirectPath('/pricing', 'STUDENT')).toBe(true);

      expect(isSafeInternalRedirectPath('/admin/exams', 'ADMIN')).toBe(true);
      expect(isSafeInternalRedirectPath('/admin/question-bank?subject=MATH', 'ADMIN')).toBe(true);
      expect(isSafeInternalRedirectPath('/admin/review-queue', 'ADMIN')).toBe(true);
      expect(isSafeInternalRedirectPath('/pricing', 'ADMIN')).toBe(true);
    });
  });

  describe('normalizeBackendRole, isSuperAdminRole & getDefaultHomeForRole', () => {
    it('normalizes known roles case-insensitively and defaults unknown/null to STUDENT', () => {
      expect(normalizeBackendRole('super_admin')).toBe('SUPER_ADMIN');
      expect(normalizeBackendRole('CONTENT_ADMIN')).toBe('CONTENT_ADMIN');
      expect(normalizeBackendRole('collaborator')).toBe('COLLABORATOR');
      expect(normalizeBackendRole('STUDENT')).toBe('STUDENT');
      expect(normalizeBackendRole('GUEST')).toBe('STUDENT');
      expect(normalizeBackendRole(null)).toBe('STUDENT');
      expect(normalizeBackendRole(undefined)).toBe('STUDENT');
    });

    it('returns the exact default landing route for every role', () => {
      const expectedHomes: Record<BackendRole, string> = {
        SUPER_ADMIN: '/admin/exams',
        CONTENT_ADMIN: '/admin/exams',
        COLLABORATOR: '/admin/question-bank',
        STUDENT: '/student/lobby'
      };
      for (const [role, home] of Object.entries(expectedHomes)) {
        expect(getDefaultHomeForRole(role)).toBe(home);
      }
      expect(getDefaultHomeForRole(undefined)).toBe('/student/lobby');
    });

    it('identifies SUPER_ADMIN exclusively via isSuperAdminRole', () => {
      expect(isSuperAdminRole('SUPER_ADMIN')).toBe(true);
      expect(isSuperAdminRole('super_admin')).toBe(true);
      expect(isSuperAdminRole('CONTENT_ADMIN')).toBe(false);
      expect(isSuperAdminRole('COLLABORATOR')).toBe(false);
      expect(isSuperAdminRole('STUDENT')).toBe(false);
      expect(isSuperAdminRole(null)).toBe(false);
    });
  });

  describe('canAccessAdminTab full role matrix', () => {
    it('grants SUPER_ADMIN access to all 15 admin tabs', () => {
      for (const tab of ALL_ADMIN_TABS) {
        expect(canAccessAdminTab('SUPER_ADMIN', tab)).toBe(true);
      }
    });

    it('grants CONTENT_ADMIN content/exam/commerce-catalog tabs but denies users, transactions, audit-logs', () => {
      const deniedForContentAdmin = new Set<AdminTabKey>(['transactions', 'users', 'audit-logs']);
      for (const tab of ALL_ADMIN_TABS) {
        expect(canAccessAdminTab('CONTENT_ADMIN', tab)).toBe(!deniedForContentAdmin.has(tab));
      }
    });

    it('limits COLLABORATOR strictly to question-bank and settings', () => {
      const allowedForCollaborator = new Set<AdminTabKey>(['question-bank', 'settings']);
      for (const tab of ALL_ADMIN_TABS) {
        expect(canAccessAdminTab('COLLABORATOR', tab)).toBe(allowedForCollaborator.has(tab));
      }
    });

    it('denies STUDENT and unknown roles access to every admin tab', () => {
      for (const tab of ALL_ADMIN_TABS) {
        expect(canAccessAdminTab('STUDENT', tab)).toBe(false);
        expect(canAccessAdminTab(null, tab)).toBe(false);
        expect(canAccessAdminTab('UNKNOWN', tab)).toBe(false);
      }
    });
  });
});
