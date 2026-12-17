import { describe, expect, it } from 'vitest';
import type { ExamItem } from '../types/exam';
import {
  STUDENT_NAV_ITEMS,
  TAB_TITLES,
  TAB_TO_PATH,
  buildFallbackExamDetail,
  getDocumentTitle,
  getTabFromPath
} from './routeConfig';

describe('routeConfig helpers & route map consistency', () => {
  describe('TAB_TO_PATH, TAB_TITLES & STUDENT_NAV_ITEMS consistency', () => {
    it('maps every TAB_TO_PATH entry back to itself via getTabFromPath and defines a title', () => {
      for (const [tab, path] of Object.entries(TAB_TO_PATH)) {
        expect(getTabFromPath(path)).toBe(tab);
        expect(TAB_TITLES[tab]).toBeTruthy();
      }
    });

    it('ensures every student navigation item points to a resolvable tab with valid activeTabs', () => {
      for (const nav of STUDENT_NAV_ITEMS) {
        const resolvedTab = getTabFromPath(nav.path);
        expect(nav.activeTabs).toContain(resolvedTab);
        for (const activeTab of nav.activeTabs) {
          expect(TAB_TITLES[activeTab]).toBeTruthy();
        }
      }
    });
  });

  describe('getTabFromPath', () => {
    it('prioritizes /admin/exams/new as create-exam instead of matching /admin/exams prefix', () => {
      expect(getTabFromPath('/admin/exams/new')).toBe('create-exam');
      expect(getTabFromPath('/admin/exams')).toBe('exams');
      expect(getTabFromPath('/admin/exams/42/edit')).toBe('exams');
    });

    it('resolves all student CBT routes including lobby, active workspace, and scorecard result', () => {
      expect(getTabFromPath('/student/lobby')).toBe('student-lobby');
      expect(getTabFromPath('/student/lobby/2')).toBe('student-lobby');
      expect(getTabFromPath('/student/sessions/901')).toBe('student-workspace');
      expect(getTabFromPath('/student/sessions/901/result')).toBe('student-scorecard');
      expect(getTabFromPath('/student/pricing')).toBe('student-pricing');
      expect(getTabFromPath('/student/billing')).toBe('student-billing');
      expect(getTabFromPath('/student/admission')).toBe('student-admission');
      expect(getTabFromPath('/student/settings')).toBe('student-settings');
    });

    it('returns empty string for public and unrecognized paths', () => {
      expect(getTabFromPath('/')).toBe('');
      expect(getTabFromPath('/login')).toBe('');
      expect(getTabFromPath('/pricing')).toBe('');
      expect(getTabFromPath('/not-a-real-route')).toBe('');
    });
  });

  describe('getDocumentTitle', () => {
    it('formats title from TAB_TITLES when currentTab is recognized', () => {
      expect(getDocumentTitle('/admin/exams', 'exams')).toBe(
        'Quản lý đề thi V-SAT 2026 — V-SAT Compass'
      );
      expect(getDocumentTitle('/student/sessions/1/result', 'student-scorecard')).toBe(
        'Bảng điểm & Rà soát kết quả — V-SAT Compass'
      );
    });

    it('formats titles for all public routes when currentTab is empty', () => {
      expect(getDocumentTitle('/login', '')).toBe('Đăng nhập — V-SAT Compass');
      expect(getDocumentTitle('/register', '')).toBe('Đăng ký tài khoản — V-SAT Compass');
      expect(getDocumentTitle('/forgot-password', '')).toBe('Khôi phục mật khẩu — V-SAT Compass');
      expect(getDocumentTitle('/reset-password', '')).toBe('Khôi phục mật khẩu — V-SAT Compass');
      expect(getDocumentTitle('/pricing', '')).toBe('Bảng giá Gói ôn thi — V-SAT Compass');
      expect(getDocumentTitle('/privacy', '')).toBe('Chính sách bảo mật — V-SAT Compass');
      expect(getDocumentTitle('/terms', '')).toBe('Điều khoản sử dụng — V-SAT Compass');
    });

    it('returns the default brand title for landing or unknown routes', () => {
      expect(getDocumentTitle('/', '')).toBe(
        'V-SAT Compass — Nền tảng Ôn luyện & Thi thử V-SAT 2026'
      );
      expect(getDocumentTitle('/unknown', 'non-existent-tab')).toBe(
        'V-SAT Compass — Nền tảng Ôn luyện & Thi thử V-SAT 2026'
      );
    });
  });

  describe('buildFallbackExamDetail', () => {
    it('preserves populated ExamItem fields and attaches PRACTICE + VSAT 2026 profile defaults', () => {
      const item: ExamItem = {
        id: 12,
        examCode: 'VSAT_MATH_2026_01',
        title: 'Đề thi thử Toán 2026 số 1',
        subjectId: 1,
        subjectName: 'Toán học',
        questionCount: 25,
        durationMinutes: 90,
        difficulty: 'HARD',
        pricingType: 'PAID',
        price: 49000,
        status: 'PUBLISHED',
        lockVersion: 3
      };

      const detail = buildFallbackExamDetail(item);
      expect(detail).toEqual({
        id: 12,
        examCode: 'VSAT_MATH_2026_01',
        title: 'Đề thi thử Toán 2026 số 1',
        subjectId: 1,
        subjectName: 'Toán học',
        questionCount: 25,
        durationMinutes: 90,
        difficulty: 'HARD',
        pricingType: 'PAID',
        price: 49000,
        status: 'PUBLISHED',
        lockVersion: 3,
        deliveryMode: 'PRACTICE',
        scoringProfileCode: 'VSAT_2026_DRAFT_SPEC_150'
      });
    });

    it('infers expected V-SAT duration (90m for Math/Lit, 60m for others) when durationMinutes is 0', () => {
      const mathFallback = buildFallbackExamDetail({
        id: 1,
        examCode: 'VSAT_MATH_01',
        title: 'Toán',
        subjectId: 1,
        questionCount: 0,
        durationMinutes: 0,
        difficulty: 'MEDIUM',
        pricingType: 'FREE',
        status: 'DRAFT'
      });
      expect(mathFallback.durationMinutes).toBe(90);
      expect(mathFallback.price).toBe(0);
      expect(mathFallback.lockVersion).toBe(0);

      const engFallback = buildFallbackExamDetail({
        id: 2,
        examCode: 'VSAT_ENG_01',
        title: 'Tiếng Anh',
        subjectId: 2,
        questionCount: 0,
        durationMinutes: 0,
        difficulty: 'MEDIUM',
        pricingType: 'FREE',
        status: 'DRAFT'
      });
      expect(engFallback.durationMinutes).toBe(60);
    });
  });
});
