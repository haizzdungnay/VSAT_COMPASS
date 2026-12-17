import type {
  AdminPackagePayload,
  AdminPackageUpdateRequest,
  PackageSummaryItem,
  PackageType
} from '../../types/commerce';

export const PACKAGE_TYPES: PackageType[] = [
  'SINGLE_EXAM',
  'SUBJECT_PACK',
  'COMBO_PACK',
  'SUBSCRIPTION'
];

export interface PackageFormValues {
  code: string;
  name: string;
  description: string;
  packageType: PackageType;
  subjectId: string;
  price: string;
  originalPrice: string;
  durationDays: string;
  aiDailyQuota: string;
  isActive: boolean;
  selectedExamIds: number[];
}

export const INITIAL_PACKAGE_FORM_VALUES: PackageFormValues = {
  code: '',
  name: '',
  description: '',
  packageType: 'COMBO_PACK',
  subjectId: '',
  price: '99000',
  originalPrice: '149000',
  durationDays: '90',
  aiDailyQuota: '20',
  isActive: true,
  selectedExamIds: []
};

export function packageSummaryToFormValues(pkg: PackageSummaryItem): PackageFormValues {
  return {
    code: pkg.code,
    name: pkg.name,
    description: pkg.description || '',
    packageType: pkg.packageType,
    subjectId: pkg.subjectId ? String(pkg.subjectId) : '',
    price: String(pkg.price ?? 0),
    originalPrice:
      pkg.originalPrice !== null && pkg.originalPrice !== undefined
        ? String(pkg.originalPrice)
        : '',
    durationDays: pkg.durationDays ? String(pkg.durationDays) : '',
    aiDailyQuota: pkg.aiDailyQuota ? String(pkg.aiDailyQuota) : '',
    isActive: Boolean(pkg.isActive),
    selectedExamIds: []
  };
}

export function validatePackageForm(values: PackageFormValues, isEditing: boolean): string | null {
  const trimmedCode = values.code.trim().toUpperCase();
  if (!isEditing && !/^[A-Z][A-Z0-9_]{2,49}$/.test(trimmedCode)) {
    return 'Mã gói phải bắt đầu bằng chữ in hoa, dài 3–50 ký tự (chỉ gồm A-Z, 0-9, _).';
  }
  if (!values.name.trim()) {
    return 'Tên gói không được để trống.';
  }
  return null;
}

export function buildPackageCreatePayload(values: PackageFormValues): AdminPackagePayload {
  return {
    code: values.code.trim().toUpperCase(),
    name: values.name.trim(),
    description: values.description.trim() || undefined,
    packageType: values.packageType,
    subjectId: values.subjectId ? Number(values.subjectId) : null,
    price: Math.max(0, Number(values.price) || 0),
    originalPrice: values.originalPrice.trim() ? Math.max(0, Number(values.originalPrice)) : null,
    durationDays: values.durationDays.trim() ? Math.max(1, Number(values.durationDays)) : null,
    aiDailyQuota: values.aiDailyQuota.trim() ? Math.max(1, Number(values.aiDailyQuota)) : null,
    isActive: values.isActive,
    examIds: values.selectedExamIds
  };
}

export function buildPackageUpdatePayload(
  values: PackageFormValues,
  initialPkg: PackageSummaryItem | null
): AdminPackageUpdateRequest {
  const basePayload = buildPackageCreatePayload(values);
  return {
    ...basePayload,
    code: undefined,
    clearOriginalPrice:
      initialPkg?.originalPrice !== null &&
      initialPkg?.originalPrice !== undefined &&
      !values.originalPrice.trim()
        ? true
        : undefined,
    clearDurationDays:
      initialPkg?.durationDays !== null &&
      initialPkg?.durationDays !== undefined &&
      !values.durationDays.trim()
        ? true
        : undefined,
    clearAiDailyQuota:
      initialPkg?.aiDailyQuota !== null &&
      initialPkg?.aiDailyQuota !== undefined &&
      !values.aiDailyQuota.trim()
        ? true
        : undefined,
    clearSubjectId:
      initialPkg?.subjectId !== null &&
      initialPkg?.subjectId !== undefined &&
      !values.subjectId
        ? true
        : undefined
  };
}
