import { getExpectedVsatDuration } from '../../types/exam';
import type { DeliveryMode, DifficultyLevel, ExamPricingType } from '../../types/exam';
import type {
  PublicExamSummary,
  PublicExamWindow,
  QuestionAnswerKeyItem,
  QuestionGroupContent,
  QuestionOption,
  StudentExamMode,
  StudentMatchingChoice,
  StudentQuestionContent,
  StudentQuestionType,
  StudentSessionInfo,
  StudentTrueFalseItem
} from '../../types/student-cbt';
import type { RawOptionPayload } from './types';
import { getSubjectNameById } from './subjectCatalog';

export interface RawPublicExamPayload {
  id: number;
  examCode?: string;
  title?: string;
  subjectId?: number;
  subjectName?: string;
  questionCount?: number;
  durationMinutes?: number;
  difficulty?: DifficultyLevel;
  totalAttempts?: number;
  avgScore?: number;
  description?: string;
  pricingType?: ExamPricingType;
  price?: number | string | null;
  hasAccess?: boolean;
}

export interface RawPublicWindowPayload {
  id: number;
  windowCode?: string;
  title?: string;
  name?: string;
  examId?: number;
  examCode?: string;
  examTitle?: string;
  subjectName?: string;
  mode?: DeliveryMode | StudentExamMode;
  startAt?: string;
  endAt?: string;
  status?: 'UPCOMING' | 'RUNNING' | 'CLOSED';
  activeCandidates?: number;
}

export interface RawSessionPayload {
  id: number;
  examId?: number;
  mode?: StudentExamMode;
  status?: 'IN_PROGRESS' | 'SUBMITTED' | 'EXPIRED';
  score?: number;
  scorePercentage?: number;
  rawScore?: number;
  maxRawScore?: number;
  correctCount?: number;
  totalQuestions?: number;
  timeSpentSeconds?: number;
  startedAt?: string;
  deadlineAt?: string | null;
  submittedAt?: string;
  orderedQuestionIds?: number[];
  scoreReleased?: boolean;
  answersReleased?: boolean;
  resultPolicy?: string;
  resultAvailableAt?: string | null;
  variantId?: number | null;
  variantCode?: string | null;
}

export interface RawStudentQuestionPayload {
  id: number;
  questionCode?: string;
  questionGroupId?: number;
  questionGroup?: QuestionGroupContent;
  content?: string;
  imageUrl?: string | null;
  questionType?: StudentQuestionType;
  difficulty?: string;
  order?: number;
  partNumber?: 1 | 2 | 3 | 4;
  audioUrl?: string | null;
  audioDurationSec?: number | null;
  maxPlays?: number | null;
  trueFalseItems?: StudentTrueFalseItem[];
  matchingChoices?: StudentMatchingChoice[];
  options?: RawOptionPayload[];
}

export interface RawSessionAnswerItem {
  questionId?: number;
  id?: number;
  selectedOptionId?: number;
  answerPayload?: Record<string, unknown>;
  bookmarked?: boolean;
  timeSpentSeconds?: number;
}

interface RawAnswerKeyItemPayload {
  questionId?: number;
  id?: number;
  correctOptionIds?: number[];
  correctTrueFalse?: Record<string, boolean>;
  correctShortAnswer?: string;
  correctMatching?: Record<string, string>;
  explanation?: string;
}

export interface RawSessionAnswerKeysPayload {
  sessionId?: number;
  examId?: number;
  questions?: RawAnswerKeyItemPayload[];
}

export function mapPublicExamSummary(
  item: RawPublicExamPayload,
  applyListDefaults = false
): PublicExamSummary {
  const subjectId = item.subjectId || 1;
  const pricingType = item.pricingType || 'FREE';
  return {
    id: item.id,
    examCode: item.examCode || `VSAT_EXAM_${item.id}`,
    title: item.title || (applyListDefaults ? 'Đề thi V-SAT 2026' : ''),
    subjectId,
    subjectName: item.subjectName || getSubjectNameById(subjectId),
    questionCount: item.questionCount ?? (applyListDefaults ? 25 : 0),
    durationMinutes: item.durationMinutes || getExpectedVsatDuration(subjectId),
    difficulty: item.difficulty || 'MEDIUM',
    totalAttempts: applyListDefaults ? (item.totalAttempts || 0) : item.totalAttempts,
    avgScore: item.avgScore,
    description: item.description,
    pricingType,
    price: item.price !== undefined && item.price !== null ? Number(item.price) : 0,
    hasAccess: item.hasAccess !== undefined ? Boolean(item.hasAccess) : pricingType === 'FREE'
  };
}

export function mapPublicExamWindow(w: RawPublicWindowPayload): PublicExamWindow {
  return {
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
  };
}

export function mapStudentSessionInfo(
  info: RawSessionPayload,
  overrides: Partial<StudentSessionInfo> = {}
): StudentSessionInfo {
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
    deadlineAt: info.deadlineAt ?? null,
    submittedAt: info.submittedAt,
    orderedQuestionIds: info.orderedQuestionIds || [],
    scoreReleased: info.scoreReleased,
    answersReleased: info.answersReleased,
    resultPolicy: info.resultPolicy,
    resultAvailableAt: info.resultAvailableAt,
    variantId: info.variantId,
    variantCode: info.variantCode,
    ...overrides
  };
}

export function mapStudentQuestionContent(q: RawStudentQuestionPayload): StudentQuestionContent {
  const questionType: StudentQuestionType = q.questionType || 'SINGLE_CHOICE';
  const mappedOptions: QuestionOption[] | undefined = Array.isArray(q.options)
    ? q.options.map((opt, idx) => {
        let defaultLabel = String.fromCharCode(65 + idx);
        if (questionType === 'MATCHING') {
          defaultLabel = String(idx + 1);
        } else if (questionType === 'TRUE_FALSE') {
          defaultLabel = String.fromCharCode(97 + idx);
        }
        const rawText = opt.optionText ?? opt.content ?? '';
        const optionText =
          questionType === 'MATCHING' && rawText.includes('⇄')
            ? rawText.split('⇄')[0].trim()
            : rawText;
        return {
          id: opt.id ?? idx + 1,
          optionLabel: opt.optionLabel || defaultLabel,
          optionText,
          imageUrl: opt.imageUrl || null
        };
      })
    : undefined;

  const derivedTrueFalseItems =
    questionType === 'TRUE_FALSE' &&
    (!Array.isArray(q.trueFalseItems) || q.trueFalseItems.length === 0) &&
    mappedOptions?.length
      ? mappedOptions.map((opt, idx) => ({
          key: (opt.optionLabel || String.fromCharCode(97 + idx)).toLowerCase(),
          text: opt.optionText
        }))
      : q.trueFalseItems;

  return {
    id: q.id,
    questionCode: q.questionCode || `Q_${q.id}`,
    questionGroupId: q.questionGroupId,
    questionGroup: q.questionGroup,
    content: q.content || '',
    imageUrl: q.imageUrl || null,
    questionType,
    difficulty: q.difficulty,
    order: q.order,
    partNumber: q.partNumber,
    audioUrl: q.audioUrl || q.questionGroup?.audioUrl || null,
    audioDurationSec: q.audioDurationSec || q.questionGroup?.audioDurationSec || null,
    maxPlays: q.maxPlays || q.questionGroup?.maxPlays || 2,
    trueFalseItems: derivedTrueFalseItems,
    matchingChoices: Array.isArray(q.matchingChoices) ? q.matchingChoices : undefined,
    options: mappedOptions
  };
}

export function mapAnswerKeyItem(q: RawAnswerKeyItemPayload): QuestionAnswerKeyItem {
  return {
    questionId: q.questionId ?? q.id ?? 0,
    correctOptionIds: q.correctOptionIds,
    correctTrueFalse: q.correctTrueFalse,
    correctShortAnswer: q.correctShortAnswer,
    correctMatching: q.correctMatching,
    explanation: q.explanation
  };
}
