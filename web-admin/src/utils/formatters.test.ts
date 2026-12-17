import { describe, expect, it } from 'vitest';
import { ApiError } from '../services/api/session';
import { SUBJECTS } from '../services/api/subjectCatalog';
import {
  formatDate,
  formatDateTime,
  formatSpentTime,
  getErrorMessage,
  normalizeQuestionType
} from './formatters';
import {
  getCognitiveLevelMeta,
  getQuestionStatusBadge,
  getQuestionTypeLabel,
  getQuestionTypeMeta,
  getQuestionTypePartLabel,
  getSubjectIdByCode
} from './questionLabels';

describe('formatters utilities', () => {
  describe('formatDateTime', () => {
    it('formats valid local ISO timestamp in vi-VN locale without seconds by default', () => {
      const iso = '2026-06-15T08:30:45';
      const formatted = formatDateTime(iso);
      expect(formatted).toContain('15/06/2026');
      expect(formatted).toContain('08:30');
      expect(formatted).not.toContain('45');
    });

    it('includes seconds when includeSeconds option is enabled', () => {
      const iso = '2026-06-15T08:30:45';
      const formatted = formatDateTime(iso, { includeSeconds: true });
      expect(formatted).toContain('15/06/2026');
      expect(formatted).toContain('08:30:45');
    });

    it('returns default em-dash fallback for null, undefined, blank, or invalid dates', () => {
      expect(formatDateTime(null)).toBe('—');
      expect(formatDateTime(undefined)).toBe('—');
      expect(formatDateTime('')).toBe('—');
      expect(formatDateTime('   ')).toBe('—');
      expect(formatDateTime('not-a-valid-iso-date')).toBe('—');
    });

    it('uses custom fallback string when provided', () => {
      expect(formatDateTime(null, { fallback: 'Chưa cập nhật' })).toBe('Chưa cập nhật');
      expect(formatDateTime('invalid', { fallback: 'N/A' })).toBe('N/A');
    });
  });

  describe('formatDate', () => {
    it('formats valid ISO date string in dd/MM/yyyy format', () => {
      expect(formatDate('2026-06-15T08:30:00')).toBe('15/06/2026');
    });

    it('returns default or custom fallback for invalid or missing input', () => {
      expect(formatDate(null)).toBe('—');
      expect(formatDate(undefined)).toBe('—');
      expect(formatDate('  ')).toBe('—');
      expect(formatDate('2026-99-99')).toBe('—');
      expect(formatDate(undefined, 'Chưa có ngày')).toBe('Chưa có ngày');
    });
  });

  describe('formatSpentTime', () => {
    it('returns 00:00 for null, undefined, zero, negative, or non-finite values', () => {
      expect(formatSpentTime(null)).toBe('00:00');
      expect(formatSpentTime(undefined)).toBe('00:00');
      expect(formatSpentTime(0)).toBe('00:00');
      expect(formatSpentTime(-45)).toBe('00:00');
      expect(formatSpentTime(Number.NaN)).toBe('00:00');
      expect(formatSpentTime(Number.POSITIVE_INFINITY)).toBe('00:00');
    });

    it('formats durations under 60 seconds with 0 phút prefix', () => {
      expect(formatSpentTime(1)).toBe('0 phút 1 giây');
      expect(formatSpentTime(45)).toBe('0 phút 45 giây');
      expect(formatSpentTime(59)).toBe('0 phút 59 giây');
    });

    it('omits trailing seconds for exact minute multiples', () => {
      expect(formatSpentTime(60)).toBe('1 phút');
      expect(formatSpentTime(1800)).toBe('30 phút');
      expect(formatSpentTime(5400)).toBe('90 phút');
    });

    it('formats combined minutes and seconds and floors fractional seconds', () => {
      expect(formatSpentTime(95)).toBe('1 phút 35 giây');
      expect(formatSpentTime(3661)).toBe('61 phút 1 giây');
      expect(formatSpentTime(125.9)).toBe('2 phút 5 giây');
    });
  });

  describe('getErrorMessage', () => {
    it('extracts trimmed message from Error and ApiError instances', () => {
      expect(getErrorMessage(new Error('  Phiên thi đã hết hạn  '), 'Fallback')).toBe(
        'Phiên thi đã hết hạn'
      );
      expect(
        getErrorMessage(new ApiError('Chỉ Quản trị cấp cao mới được phép', 403, 'FORBIDDEN'), 'Fallback')
      ).toBe('Chỉ Quản trị cấp cao mới được phép');
    });

    it('falls back when Error has an empty or whitespace-only message', () => {
      expect(getErrorMessage(new Error(''), 'Lỗi mặc định')).toBe('Lỗi mặc định');
      expect(getErrorMessage(new Error('   '), 'Lỗi mặc định')).toBe('Lỗi mặc định');
    });

    it('extracts trimmed non-empty strings and falls back on blank strings or unknown objects', () => {
      expect(getErrorMessage('  Không tìm thấy đề thi  ', 'Fallback')).toBe('Không tìm thấy đề thi');
      expect(getErrorMessage('', 'Fallback')).toBe('Fallback');
      expect(getErrorMessage('   ', 'Fallback')).toBe('Fallback');
      expect(getErrorMessage({ message: 'ignored' }, 'Fallback')).toBe('Fallback');
      expect(getErrorMessage(null, 'Fallback')).toBe('Fallback');
      expect(getErrorMessage(undefined, 'Fallback')).toBe('Fallback');
      expect(getErrorMessage(500, 'Fallback')).toBe('Fallback');
    });
  });

  describe('normalizeQuestionType', () => {
    it('maps MCQ and TF shorthands to canonical V-SAT types', () => {
      expect(normalizeQuestionType('mcq')).toBe('SINGLE_CHOICE');
      expect(normalizeQuestionType('  MCQ  ')).toBe('SINGLE_CHOICE');
      expect(normalizeQuestionType('tf')).toBe('TRUE_FALSE');
      expect(normalizeQuestionType(' TF ')).toBe('TRUE_FALSE');
    });

    it('uppercases and trims other types and returns empty string for blank/nullish values', () => {
      expect(normalizeQuestionType(' matching ')).toBe('MATCHING');
      expect(normalizeQuestionType('short_answer')).toBe('SHORT_ANSWER');
      expect(normalizeQuestionType(null)).toBe('');
      expect(normalizeQuestionType(undefined)).toBe('');
      expect(normalizeQuestionType('   ')).toBe('');
    });
  });
});

describe('questionLabels utilities', () => {
  describe('getQuestionTypeMeta & label accessors', () => {
    it('returns complete metadata for all 4 V-SAT types and extra supported types', () => {
      expect(getQuestionTypeMeta('true_false').partLabel).toBe('Phần 1: Đúng / Sai');
      expect(getQuestionTypeLabel('TRUE_FALSE')).toBe('Đúng / Sai');
      expect(getQuestionTypePartLabel('SINGLE_CHOICE')).toBe('Phần 2: MCQ 4 lựa chọn');
      expect(getQuestionTypeLabel('MATCHING')).toBe('Ghép hợp');
      expect(getQuestionTypeLabel('SHORT_ANSWER')).toBe('Trả lời ngắn');
      expect(getQuestionTypeMeta('MULTIPLE_CHOICE').shortLabel).toBe('Nhiều lựa chọn');
      expect(getQuestionTypeMeta('FILL_IN_BLANK').shortLabel).toBe('Điền khuyết');
    });

    it('builds safe neutral fallback metadata for unknown or empty types', () => {
      const unknownMeta = getQuestionTypeMeta('essay');
      expect(unknownMeta.type).toBe('ESSAY');
      expect(unknownMeta.shortLabel).toBe('ESSAY');
      expect(unknownMeta.badgeClass).toContain('bg-slate-100');

      const emptyMeta = getQuestionTypeMeta(null);
      expect(emptyMeta.label).toBe('Không rõ');
      expect(emptyMeta.shortLabel).toBe('Không rõ');
    });
  });

  describe('getQuestionStatusBadge', () => {
    it.each([
      ['DRAFT', 'Bản nháp', 'bg-slate-100', 'bg-slate-500'],
      ['PENDING_REVIEW', 'Chờ duyệt', 'bg-amber-100', 'bg-amber-600'],
      ['NEEDS_REVISION', 'Yêu cầu sửa', 'bg-orange-100', 'bg-orange-600'],
      ['APPROVED', 'Đã duyệt', 'bg-emerald-100', 'bg-emerald-600'],
      ['PUBLISHED', 'Đã phát hành', 'bg-blue-100', 'bg-blue-600'],
      ['HIDDEN', 'Đang ẩn', 'bg-slate-100', 'bg-slate-500'],
      ['ARCHIVED', 'Đã từ chối', 'bg-rose-100', 'bg-rose-600']
    ] as const)(
      'returns expected badge metadata for status %s',
      (status, expectedLabel, expectedBadgeToken, expectedDotClass) => {
        const badge = getQuestionStatusBadge(status);
        expect(badge.label).toBe(expectedLabel);
        expect(badge.badgeClass).toContain(expectedBadgeToken);
        expect(badge.dotClass).toBe(expectedDotClass);
      }
    );

    it('normalizes whitespace/case and provides fallback for unknown statuses', () => {
      expect(getQuestionStatusBadge(' approved ').label).toBe('Đã duyệt');
      const fallback = getQuestionStatusBadge('CUSTOM_STATE');
      expect(fallback.label).toBe('CUSTOM_STATE');
      expect(fallback.dotClass).toBe('bg-slate-500');
      expect(getQuestionStatusBadge(null).label).toBe('Không rõ');
    });
  });

  describe('getCognitiveLevelMeta', () => {
    it('returns Vietnamese label and shortCode for all 4 cognitive levels plus fallback', () => {
      expect(getCognitiveLevelMeta('RECOGNITION').shortCode).toBe('NB');
      expect(getCognitiveLevelMeta('UNDERSTANDING').shortCode).toBe('TH');
      expect(getCognitiveLevelMeta('APPLICATION').shortCode).toBe('VD');
      expect(getCognitiveLevelMeta('HIGH_APPLICATION').shortCode).toBe('VDC');
      expect(getCognitiveLevelMeta('HIGH_APPLICATION').badgeLabel).toBe('Vận dụng cao (VDC)');

      const fallback = getCognitiveLevelMeta(undefined);
      expect(fallback.shortCode).toBe('');
      expect(fallback.label).toBe('Thông hiểu');
    });
  });

  describe('getSubjectIdByCode', () => {
    it('resolves subject numeric IDs case-insensitively and ignores ALL/blank/unknown codes', () => {
      expect(getSubjectIdByCode(SUBJECTS, 'MATH')).toBe(1);
      expect(getSubjectIdByCode(SUBJECTS, ' eng ')).toBe(2);
      expect(getSubjectIdByCode(SUBJECTS, 'lit')).toBe(8);
      expect(getSubjectIdByCode(SUBJECTS, 'ALL')).toBeUndefined();
      expect(getSubjectIdByCode(SUBJECTS, 'all')).toBeUndefined();
      expect(getSubjectIdByCode(SUBJECTS, '')).toBeUndefined();
      expect(getSubjectIdByCode(SUBJECTS, null)).toBeUndefined();
      expect(getSubjectIdByCode(SUBJECTS, 'UNKNOWN')).toBeUndefined();
    });
  });
});
