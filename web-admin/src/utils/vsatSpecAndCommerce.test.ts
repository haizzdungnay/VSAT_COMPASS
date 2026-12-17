import { describe, expect, it } from 'vitest';
import {
  VSAT_SPEC,
  VSAT_PART_COUNTS,
  getExpectedVsatDuration,
  formatExamStatusVi,
  formatQuestionStatusVi,
  formatDifficultyVi,
  formatCognitiveLevelVi,
  formatSessionStatusVi
} from '../types/exam';
import {
  computeRemainingSeconds,
  formatCountdown,
  mergeAudioPlayCounts,
  formatVnd,
  formatVndStrict,
  computeDiscountPercent,
  getOrderQrUrl,
  isPaymentOrderCompleted,
  formatPackageTypeVi,
  formatTransactionStatusVi,
  validatePasswordStrength
} from './cbt';
import {
  canAccessAdminTab,
  getDefaultHomeForRole,
  isSuperAdminRole,
  normalizeBackendRole
} from './rbac';

describe('V-SAT 2026 specification & duration single source of truth', () => {
  it('sums exactly 25 questions and 150 raw points at 6.0 points per question', () => {
    const totalQuestions =
      VSAT_PART_COUNTS.TRUE_FALSE +
      VSAT_PART_COUNTS.SINGLE_CHOICE +
      VSAT_PART_COUNTS.MATCHING +
      VSAT_PART_COUNTS.SHORT_ANSWER;

    expect(VSAT_PART_COUNTS.TRUE_FALSE).toBe(9);
    expect(VSAT_PART_COUNTS.SINGLE_CHOICE).toBe(6);
    expect(VSAT_PART_COUNTS.MATCHING).toBe(5);
    expect(VSAT_PART_COUNTS.SHORT_ANSWER).toBe(5);
    expect(VSAT_SPEC.pointsPerQuestion).toBe(6);
    expect(VSAT_SPEC.parts).toHaveLength(4);
    expect(totalQuestions).toBe(VSAT_SPEC.totalQuestions);
    expect(totalQuestions * VSAT_SPEC.pointsPerQuestion).toBe(VSAT_SPEC.maxRawScore);
    expect(VSAT_SPEC.parts.reduce((sum, p) => sum + p.totalPoints, 0)).toBe(150);
  });

  it('assigns 90 minutes to MATH and LIT, and 60 minutes to the other 6 subjects', () => {
    expect(getExpectedVsatDuration(1, 'MATH')).toBe(90);
    expect(getExpectedVsatDuration(8, 'LIT')).toBe(90);
    expect(getExpectedVsatDuration(2, 'ENG')).toBe(60);
    expect(getExpectedVsatDuration(3, 'PHY')).toBe(60);
    expect(getExpectedVsatDuration(4, 'CHEM')).toBe(60);
    expect(getExpectedVsatDuration(5, 'BIO')).toBe(60);
    expect(getExpectedVsatDuration(6, 'HIS')).toBe(60);
    expect(getExpectedVsatDuration(7, 'GEO')).toBe(60);
  });

  it('localizes exam, question, difficulty, cognitive, and session status enums to Vietnamese', () => {
    expect(formatExamStatusVi('PUBLISHED')).toBe('Đã xuất bản');
    expect(formatExamStatusVi('DRAFT')).toBe('Bản nháp');
    expect(formatQuestionStatusVi('PENDING_REVIEW')).toBe('Chờ duyệt');
    expect(formatDifficultyVi('VERY_HARD')).toBe('Rất khó');
    expect(formatCognitiveLevelVi('HIGH_APPLICATION')).toBe('Vận dụng cao');
    expect(formatSessionStatusVi('IN_PROGRESS')).toBe('Đang làm bài');
  });
});

describe('CBT timer calculation & audio play merge', () => {
  it('computes accurate remaining seconds from deadlineAt across reloads', () => {
    const now = Date.parse('2026-06-01T08:30:00Z');
    const deadlineAt = '2026-06-01T09:15:30Z'; // 45m30s left
    expect(computeRemainingSeconds({ startedAt: '2026-06-01T07:45:30Z', deadlineAt }, 90, now)).toBe(2730);
    expect(formatCountdown(2730)).toBe('45:30');
    expect(formatCountdown(5400)).toBe('01:30:00');
  });

  it('falls back to startedAt + durationMinutes when deadlineAt is missing and clamps at 0', () => {
    const now = Date.parse('2026-06-01T08:20:00Z');
    // Started 20 minutes ago on a 60-minute exam -> 40 minutes = 2400s left
    expect(computeRemainingSeconds({ startedAt: '2026-06-01T08:00:00Z' }, 60, now)).toBe(2400);

    // Already expired 5 minutes ago -> 0s
    const lateNow = Date.parse('2026-06-01T09:05:00Z');
    expect(computeRemainingSeconds({ startedAt: '2026-06-01T08:00:00Z' }, 60, lateNow)).toBe(0);
  });

  it('merges audio play counts with server values taking precedence', () => {
    const merged = mergeAudioPlayCounts({ q_1: 1, q_2: 1 }, { q_1: 2, q_3: 1 });
    expect(merged).toEqual({ q_1: 2, q_2: 1, q_3: 1 });
  });
});

describe('RBAC permissions & route defaults', () => {
  it('restricts COLLABORATOR strictly to question-bank and settings', () => {
    expect(canAccessAdminTab('COLLABORATOR', 'question-bank')).toBe(true);
    expect(canAccessAdminTab('COLLABORATOR', 'settings')).toBe(true);
    expect(canAccessAdminTab('COLLABORATOR', 'users')).toBe(false);
    expect(canAccessAdminTab('COLLABORATOR', 'packages')).toBe(false);
    expect(canAccessAdminTab('COLLABORATOR', 'transactions')).toBe(false);
    expect(canAccessAdminTab('COLLABORATOR', 'audit-logs')).toBe(false);
    expect(canAccessAdminTab('COLLABORATOR', 'exams')).toBe(false);
    expect(getDefaultHomeForRole('COLLABORATOR')).toBe('/admin/question-bank');
  });

  it('grants SUPER_ADMIN full access including audit-logs and transactions while separating CONTENT_ADMIN', () => {
    expect(isSuperAdminRole('SUPER_ADMIN')).toBe(true);
    expect(isSuperAdminRole('CONTENT_ADMIN')).toBe(false);
    expect(canAccessAdminTab('SUPER_ADMIN', 'audit-logs')).toBe(true);
    expect(canAccessAdminTab('SUPER_ADMIN', 'transactions')).toBe(true);
    expect(canAccessAdminTab('CONTENT_ADMIN', 'exams')).toBe(true);
    expect(canAccessAdminTab('CONTENT_ADMIN', 'packages')).toBe(true);
    expect(canAccessAdminTab('CONTENT_ADMIN', 'users')).toBe(false);
    expect(canAccessAdminTab('CONTENT_ADMIN', 'audit-logs')).toBe(false);
    expect(normalizeBackendRole(null)).toBe('STUDENT');
    expect(getDefaultHomeForRole('STUDENT')).toBe('/student/lobby');
  });
});

describe('Commerce pricing, VietQR, and password validation helpers', () => {
  it('formats VND prices and computes discounts accurately', () => {
    expect(formatVnd(0)).toBe('Miễn phí');
    expect(formatVndStrict(0)).toBe('0đ');
    expect(formatVnd(199000)).toContain('199');
    expect(computeDiscountPercent(149000, 299000)).toBe(50);
    expect(computeDiscountPercent(200000, 200000)).toBe(0);
    expect(computeDiscountPercent(100000, null)).toBe(0);
  });

  it('extracts QR URL from either qrImageUrl or qrUrl and identifies completed order statuses', () => {
    expect(
      getOrderQrUrl({
        transactionId: 1,
        orderCode: 'ORD-1',
        amount: 99000,
        status: 'PENDING',
        qrImageUrl: 'https://img.vietqr.io/test.png'
      })
    ).toBe('https://img.vietqr.io/test.png');

    expect(
      getOrderQrUrl({
        transactionId: 2,
        orderCode: 'ORD-2',
        amount: 99000,
        status: 'PENDING',
        qrUrl: 'https://img.vietqr.io/legacy.png'
      })
    ).toBe('https://img.vietqr.io/legacy.png');

    expect(isPaymentOrderCompleted('COMPLETED')).toBe(true);
    expect(isPaymentOrderCompleted('SUCCESS')).toBe(true);
    expect(isPaymentOrderCompleted('PENDING')).toBe(false);
    expect(formatPackageTypeVi('COMBO_PACK')).toBe('Combo tổ hợp');
    expect(formatTransactionStatusVi('PENDING').label).toBe('Chờ thanh toán');
  });

  it('enforces backend password complexity rules (min 8 chars, letter + number)', () => {
    expect(validatePasswordStrength('short1')).not.toBeNull();
    expect(validatePasswordStrength('onlyletters')).not.toBeNull();
    expect(validatePasswordStrength('12345678')).not.toBeNull();
    expect(validatePasswordStrength('Vsat2026!')).toBeNull();
  });
});
