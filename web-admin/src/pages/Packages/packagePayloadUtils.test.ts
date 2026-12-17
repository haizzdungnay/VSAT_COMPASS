import { describe, expect, it } from 'vitest';
import type { PackageSummaryItem } from '../../types/commerce';
import {
  INITIAL_PACKAGE_FORM_VALUES,
  buildPackageCreatePayload,
  buildPackageUpdatePayload,
  packageSummaryToFormValues,
  validatePackageForm,
  type PackageFormValues
} from './packagePayloadUtils';

function makePackageSummary(overrides: Partial<PackageSummaryItem> = {}): PackageSummaryItem {
  return {
    id: 10,
    code: 'COMBO_A00_2026',
    name: 'Combo Toán - Lý - Hóa 2026',
    description: 'Trọn bộ đề ôn thi khối A00',
    packageType: 'COMBO_PACK',
    subjectId: 1,
    price: 199000,
    originalPrice: 299000,
    examCount: 12,
    durationDays: 90,
    aiDailyQuota: 25,
    isActive: true,
    ...overrides
  };
}

describe('packagePayloadUtils', () => {
  describe('packageSummaryToFormValues', () => {
    it('maps populated and nullable fields cleanly into string form values', () => {
      const fullValues = packageSummaryToFormValues(makePackageSummary());
      expect(fullValues).toEqual({
        code: 'COMBO_A00_2026',
        name: 'Combo Toán - Lý - Hóa 2026',
        description: 'Trọn bộ đề ôn thi khối A00',
        packageType: 'COMBO_PACK',
        subjectId: '1',
        price: '199000',
        originalPrice: '299000',
        durationDays: '90',
        aiDailyQuota: '25',
        isActive: true,
        selectedExamIds: []
      });

      const sparseValues = packageSummaryToFormValues(
        makePackageSummary({
          description: null,
          subjectId: null,
          originalPrice: null,
          durationDays: null,
          aiDailyQuota: null,
          isActive: false
        })
      );
      expect(sparseValues.description).toBe('');
      expect(sparseValues.subjectId).toBe('');
      expect(sparseValues.originalPrice).toBe('');
      expect(sparseValues.durationDays).toBe('');
      expect(sparseValues.aiDailyQuota).toBe('');
      expect(sparseValues.isActive).toBe(false);
    });
  });

  describe('validatePackageForm', () => {
    it('enforces uppercase alphanumeric/underscore code format (3-50 chars) on create', () => {
      expect(
        validatePackageForm({ ...INITIAL_PACKAGE_FORM_VALUES, code: 'AB', name: 'Gói A' }, false)
      ).toContain('Mã gói');
      expect(
        validatePackageForm({ ...INITIAL_PACKAGE_FORM_VALUES, code: '1ABC', name: 'Gói A' }, false)
      ).toContain('Mã gói');
      expect(
        validatePackageForm({ ...INITIAL_PACKAGE_FORM_VALUES, code: 'PKG-2026', name: 'Gói A' }, false)
      ).toContain('Mã gói');
      expect(
        validatePackageForm(
          { ...INITIAL_PACKAGE_FORM_VALUES, code: ' vsat_pro_2026 ', name: 'Gói Pro' },
          false
        )
      ).toBeNull();
    });

    it('skips code validation when editing and always requires a non-blank name', () => {
      expect(
        validatePackageForm({ ...INITIAL_PACKAGE_FORM_VALUES, code: '', name: 'Gói hợp lệ' }, true)
      ).toBeNull();
      expect(
        validatePackageForm(
          { ...INITIAL_PACKAGE_FORM_VALUES, code: 'VALID_CODE', name: '   ' },
          false
        )
      ).toBe('Tên gói không được để trống.');
      expect(
        validatePackageForm({ ...INITIAL_PACKAGE_FORM_VALUES, code: '', name: '' }, true)
      ).toBe('Tên gói không được để trống.');
    });
  });

  describe('buildPackageCreatePayload', () => {
    it('normalizes code, trims text, clamps numeric bounds, and converts blank optional fields to null', () => {
      const form: PackageFormValues = {
        code: '  vsat_math_vip ',
        name: '  Gói Toán VIP  ',
        description: '   ',
        packageType: 'SUBJECT_PACK',
        subjectId: '1',
        price: '-5000',
        originalPrice: ' ',
        durationDays: '0',
        aiDailyQuota: '-3',
        isActive: false,
        selectedExamIds: [11, 12]
      };

      expect(buildPackageCreatePayload(form)).toEqual({
        code: 'VSAT_MATH_VIP',
        name: 'Gói Toán VIP',
        description: undefined,
        packageType: 'SUBJECT_PACK',
        subjectId: 1,
        price: 0,
        originalPrice: null,
        durationDays: 1,
        aiDailyQuota: 1,
        isActive: false,
        examIds: [11, 12]
      });
    });

    it('maps populated optional fields to numbers and preserves positive prices', () => {
      const form: PackageFormValues = {
        ...INITIAL_PACKAGE_FORM_VALUES,
        code: 'SUB_90D',
        name: 'Gói 90 ngày',
        description: 'Không giới hạn đề thi',
        subjectId: '',
        price: '149000',
        originalPrice: '249000',
        durationDays: '90',
        aiDailyQuota: '30',
        selectedExamIds: [5]
      };

      expect(buildPackageCreatePayload(form)).toEqual({
        code: 'SUB_90D',
        name: 'Gói 90 ngày',
        description: 'Không giới hạn đề thi',
        packageType: 'COMBO_PACK',
        subjectId: null,
        price: 149000,
        originalPrice: 249000,
        durationDays: 90,
        aiDailyQuota: 30,
        isActive: true,
        examIds: [5]
      });
    });
  });

  describe('buildPackageUpdatePayload (clear* flags edge cases)', () => {
    it('strips code and sets all four clear* flags when non-null initial fields are cleared', () => {
      const initialPkg = makePackageSummary({
        originalPrice: 299000,
        durationDays: 90,
        aiDailyQuota: 20,
        subjectId: 2
      });
      const clearedForm: PackageFormValues = {
        ...packageSummaryToFormValues(initialPkg),
        originalPrice: '   ',
        durationDays: '',
        aiDailyQuota: '',
        subjectId: ''
      };

      const payload = buildPackageUpdatePayload(clearedForm, initialPkg);
      expect(payload.code).toBeUndefined();
      expect(payload.clearOriginalPrice).toBe(true);
      expect(payload.clearDurationDays).toBe(true);
      expect(payload.clearAiDailyQuota).toBe(true);
      expect(payload.clearSubjectId).toBe(true);
      expect(payload.originalPrice).toBeNull();
      expect(payload.durationDays).toBeNull();
      expect(payload.aiDailyQuota).toBeNull();
      expect(payload.subjectId).toBeNull();
    });

    it('leaves clear* flags undefined when initial values were already null or remain populated', () => {
      const alreadyNullPkg = makePackageSummary({
        originalPrice: null,
        durationDays: null,
        aiDailyQuota: null,
        subjectId: null
      });
      const blankForm = packageSummaryToFormValues(alreadyNullPkg);

      const nullPayload = buildPackageUpdatePayload(blankForm, alreadyNullPkg);
      expect(nullPayload.clearOriginalPrice).toBeUndefined();
      expect(nullPayload.clearDurationDays).toBeUndefined();
      expect(nullPayload.clearAiDailyQuota).toBeUndefined();
      expect(nullPayload.clearSubjectId).toBeUndefined();

      const populatedPkg = makePackageSummary();
      const unchangedForm = packageSummaryToFormValues(populatedPkg);
      const unchangedPayload = buildPackageUpdatePayload(unchangedForm, populatedPkg);
      expect(unchangedPayload.clearOriginalPrice).toBeUndefined();
      expect(unchangedPayload.clearDurationDays).toBeUndefined();
      expect(unchangedPayload.clearAiDailyQuota).toBeUndefined();
      expect(unchangedPayload.clearSubjectId).toBeUndefined();
    });

    it('sets clearOriginalPrice when initial originalPrice was numeric 0 and user clears the field', () => {
      const zeroOriginalPkg = makePackageSummary({ originalPrice: 0 });
      const form: PackageFormValues = {
        ...packageSummaryToFormValues(zeroOriginalPkg),
        originalPrice: ''
      };
      expect(buildPackageUpdatePayload(form, zeroOriginalPkg).clearOriginalPrice).toBe(true);
    });
  });
});
