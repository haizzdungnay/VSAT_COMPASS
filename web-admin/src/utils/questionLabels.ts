import {
  VSAT_SPEC,
  formatCognitiveLevelVi,
  formatDifficultyVi,
  formatQuestionStatusVi,
  type CognitiveLevel,
  type QuestionStatus,
  type QuestionType
} from '../types/exam';

export { formatCognitiveLevelVi, formatDifficultyVi, formatQuestionStatusVi };

export interface QuestionTypeMeta {
  type: string;
  label: string;
  shortLabel: string;
  partLabel: string;
  detail: string;
  badgeClass: string;
}

export interface QuestionStatusBadgeMeta {
  label: string;
  badgeClass: string;
  dotClass: string;
}

export interface CognitiveLevelBadgeMeta {
  label: string;
  shortCode: string;
  badgeLabel: string;
  badgeClass: string;
}

const PART_BY_TYPE = new Map(VSAT_SPEC.parts.map((part) => [part.type, part]));

const QUESTION_TYPE_META: Record<QuestionType, QuestionTypeMeta> = {
  TRUE_FALSE: {
    type: 'TRUE_FALSE',
    label: PART_BY_TYPE.get('TRUE_FALSE')?.label ?? 'Trắc nghiệm Đúng/Sai (TRUE_FALSE)',
    shortLabel: PART_BY_TYPE.get('TRUE_FALSE')?.shortLabel ?? 'Đúng / Sai',
    partLabel: 'Phần 1: Đúng / Sai',
    detail: '4 ý độc lập (lũy tiến 1-2-3-6đ)',
    badgeClass: 'bg-sky-50 text-sky-800 border-sky-200'
  },
  SINGLE_CHOICE: {
    type: 'SINGLE_CHOICE',
    label: PART_BY_TYPE.get('SINGLE_CHOICE')?.label ?? 'Trắc nghiệm 4 lựa chọn (SINGLE_CHOICE)',
    shortLabel: PART_BY_TYPE.get('SINGLE_CHOICE')?.shortLabel ?? 'Trắc nghiệm 4 lựa chọn',
    partLabel: 'Phần 2: MCQ 4 lựa chọn',
    detail: '1 đáp án đúng (6đ/câu)',
    badgeClass: 'bg-blue-50 text-blue-700 border-blue-200'
  },
  MATCHING: {
    type: 'MATCHING',
    label: PART_BY_TYPE.get('MATCHING')?.label ?? 'Ghép hợp Cột A – B (MATCHING)',
    shortLabel: PART_BY_TYPE.get('MATCHING')?.shortLabel ?? 'Ghép hợp',
    partLabel: 'Phần 3: Ghép hợp',
    detail: '4 cặp tương ứng (6đ/câu)',
    badgeClass: 'bg-amber-50 text-amber-800 border-amber-200'
  },
  SHORT_ANSWER: {
    type: 'SHORT_ANSWER',
    label: PART_BY_TYPE.get('SHORT_ANSWER')?.label ?? 'Trả lời ngắn / Điền số (SHORT_ANSWER)',
    shortLabel: PART_BY_TYPE.get('SHORT_ANSWER')?.shortLabel ?? 'Trả lời ngắn',
    partLabel: 'Phần 4: Điền số / Trả lời ngắn',
    detail: 'Điền số thực hoặc chuỗi (6đ/câu)',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200'
  }
};

const EXTRA_QUESTION_TYPE_META: Record<string, QuestionTypeMeta> = {
  MULTIPLE_CHOICE: {
    type: 'MULTIPLE_CHOICE',
    label: 'Nhiều lựa chọn (MULTIPLE_CHOICE)',
    shortLabel: 'Nhiều lựa chọn',
    partLabel: 'Nhiều lựa chọn',
    detail: 'Chọn nhiều đáp án đúng',
    badgeClass: 'bg-cyan-50 text-cyan-700 border-cyan-200'
  },
  FILL_IN_BLANK: {
    type: 'FILL_IN_BLANK',
    label: 'Điền khuyết (FILL_IN_BLANK)',
    shortLabel: 'Điền khuyết',
    partLabel: 'Điền khuyết',
    detail: 'Điền từ hoặc biểu thức vào chỗ trống',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200'
  }
};

export function getQuestionTypeMeta(type?: string | null): QuestionTypeMeta {
  const key = String(type ?? '').trim().toUpperCase();
  if (key in QUESTION_TYPE_META) {
    return QUESTION_TYPE_META[key as QuestionType];
  }
  if (key in EXTRA_QUESTION_TYPE_META) {
    return EXTRA_QUESTION_TYPE_META[key];
  }
  const fallback = key || 'Không rõ';
  return {
    type: fallback,
    label: fallback,
    shortLabel: fallback,
    partLabel: fallback,
    detail: '',
    badgeClass: 'bg-slate-100 text-slate-700 border-slate-200'
  };
}

export function getQuestionTypeLabel(type?: string | null): string {
  return getQuestionTypeMeta(type).shortLabel;
}

export function getQuestionTypePartLabel(type?: string | null): string {
  return getQuestionTypeMeta(type).partLabel;
}

export function getQuestionStatusBadge(
  status?: QuestionStatus | 'HIDDEN' | string | null
): QuestionStatusBadgeMeta {
  const key = String(status ?? '').trim().toUpperCase();
  switch (key) {
    case 'DRAFT':
      return {
        label: formatQuestionStatusVi('DRAFT'),
        badgeClass: 'bg-slate-100 text-slate-700 border-slate-200',
        dotClass: 'bg-slate-500'
      };
    case 'PENDING_REVIEW':
      return {
        label: formatQuestionStatusVi('PENDING_REVIEW'),
        badgeClass: 'bg-amber-100 text-amber-800 border-amber-200',
        dotClass: 'bg-amber-600'
      };
    case 'NEEDS_REVISION':
      return {
        label: formatQuestionStatusVi('NEEDS_REVISION'),
        badgeClass: 'bg-orange-100 text-orange-800 border-orange-200',
        dotClass: 'bg-orange-600'
      };
    case 'APPROVED':
      return {
        label: formatQuestionStatusVi('APPROVED'),
        badgeClass: 'bg-emerald-100 text-emerald-800 border-emerald-200',
        dotClass: 'bg-emerald-600'
      };
    case 'PUBLISHED':
      return {
        label: formatQuestionStatusVi('PUBLISHED'),
        badgeClass: 'bg-blue-100 text-blue-800 border-blue-200',
        dotClass: 'bg-blue-600'
      };
    case 'HIDDEN':
      return {
        label: 'Đang ẩn',
        badgeClass: 'bg-slate-100 text-slate-700 border-slate-200',
        dotClass: 'bg-slate-500'
      };
    case 'ARCHIVED':
      return {
        label: formatQuestionStatusVi('ARCHIVED'),
        badgeClass: 'bg-rose-100 text-rose-800 border-rose-200',
        dotClass: 'bg-rose-600'
      };
    default:
      return {
        label: formatQuestionStatusVi(status),
        badgeClass: 'bg-slate-100 text-slate-700 border-slate-200',
        dotClass: 'bg-slate-500'
      };
  }
}

export function getCognitiveLevelMeta(
  level?: CognitiveLevel | string | null
): CognitiveLevelBadgeMeta {
  const key = String(level ?? '').trim().toUpperCase();
  const label = formatCognitiveLevelVi(key || level);
  switch (key) {
    case 'RECOGNITION':
      return {
        label,
        shortCode: 'NB',
        badgeLabel: `${label} (NB)`,
        badgeClass: 'bg-emerald-500/10 text-emerald-800 border-emerald-500/20'
      };
    case 'UNDERSTANDING':
      return {
        label,
        shortCode: 'TH',
        badgeLabel: `${label} (TH)`,
        badgeClass: 'bg-blue-500/10 text-blue-800 border-blue-500/20'
      };
    case 'APPLICATION':
      return {
        label,
        shortCode: 'VD',
        badgeLabel: `${label} (VD)`,
        badgeClass: 'bg-amber-500/10 text-amber-800 border-amber-500/20'
      };
    case 'HIGH_APPLICATION':
      return {
        label,
        shortCode: 'VDC',
        badgeLabel: `${label} (VDC)`,
        badgeClass: 'bg-rose-500/10 text-rose-800 border-rose-500/20'
      };
    default:
      return {
        label,
        shortCode: '',
        badgeLabel: label,
        badgeClass: 'bg-surface-container-high text-on-surface border-outline-variant/30'
      };
  }
}

/**
 * Pure helper to resolve a subject numeric ID from a subject list and code filter.
 */
export function getSubjectIdByCode(
  subjects: ReadonlyArray<{ id: number; code: string }>,
  code?: string | null
): number | undefined {
  if (!code) {
    return undefined;
  }
  const normalized = code.trim().toUpperCase();
  if (!normalized || normalized === 'ALL') {
    return undefined;
  }
  const match = subjects.find((subject) => subject.code.toUpperCase() === normalized);
  return match?.id;
}
