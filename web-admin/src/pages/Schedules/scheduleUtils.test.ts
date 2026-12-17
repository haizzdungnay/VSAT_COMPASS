import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  generateUniqueWindowCode,
  getDefaultScheduleTimes,
  getSubjectWindowPrefix,
  validateScheduleTimes
} from './scheduleUtils';

describe('scheduleUtils', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  describe('getDefaultScheduleTimes', () => {
    it('returns tomorrow 08:00 to 10:00 formatted for datetime-local inputs', () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date(2026, 4, 15, 14, 30, 0));

      expect(getDefaultScheduleTimes()).toEqual({
        start: '2026-05-16T08:00',
        end: '2026-05-16T10:00'
      });
    });

    it('handles month and year rollover cleanly on December 31', () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date(2026, 11, 31, 23, 0, 0));

      expect(getDefaultScheduleTimes()).toEqual({
        start: '2027-01-01T08:00',
        end: '2027-01-01T10:00'
      });
    });
  });

  describe('getSubjectWindowPrefix & generateUniqueWindowCode', () => {
    it('maps MATH to TOAN, keeps other subject codes, and falls back to VSAT for unknown IDs', () => {
      expect(getSubjectWindowPrefix(1)).toBe('TOAN');
      expect(getSubjectWindowPrefix(2)).toBe('ENG');
      expect(getSubjectWindowPrefix(8)).toBe('LIT');
      expect(getSubjectWindowPrefix(999)).toBe('VSAT');
      expect(getSubjectWindowPrefix(undefined)).toBe('VSAT');
    });

    it('generates structured CA_VSAT_<PREFIX>_<6 digits> codes using timestamp and randomness', () => {
      vi.spyOn(Date, 'now').mockReturnValue(1718456789123);
      vi.spyOn(Math, 'random').mockReturnValue(0.5);

      expect(generateUniqueWindowCode(1)).toBe('CA_VSAT_TOAN_912355');
      expect(generateUniqueWindowCode(2)).toBe('CA_VSAT_ENG_912355');
      expect(generateUniqueWindowCode(undefined)).toBe('CA_VSAT_VSAT_912355');
    });
  });

  describe('validateScheduleTimes', () => {
    it('accepts valid start < end range and returns normalized ISO strings', () => {
      const result = validateScheduleTimes('2026-06-20T08:00:00Z', '2026-06-20T10:00:00Z');
      expect(result.valid).toBe(true);
      expect(result.startIso).toBe('2026-06-20T08:00:00.000Z');
      expect(result.endIso).toBe('2026-06-20T10:00:00.000Z');
      expect(result.error).toBeUndefined();
    });

    it('rejects empty or unparseable timestamps with a Vietnamese validation message', () => {
      const invalidStart = validateScheduleTimes('', '2026-06-20T10:00:00Z');
      expect(invalidStart.valid).toBe(false);
      expect(invalidStart.error).toContain('thời gian mở ca');

      const invalidEnd = validateScheduleTimes('2026-06-20T08:00:00Z', 'invalid-date');
      expect(invalidEnd.valid).toBe(false);
      expect(invalidEnd.error).toContain('thời gian đóng ca');
    });

    it('rejects equal or inverted start/end timestamps', () => {
      const equal = validateScheduleTimes('2026-06-20T08:00:00Z', '2026-06-20T08:00:00Z');
      expect(equal.valid).toBe(false);
      expect(equal.error).toContain('phải sau thời gian mở ca');

      const inverted = validateScheduleTimes('2026-06-20T10:00:00Z', '2026-06-20T08:00:00Z');
      expect(inverted.valid).toBe(false);
      expect(inverted.error).toContain('phải sau thời gian mở ca');
    });
  });
});
