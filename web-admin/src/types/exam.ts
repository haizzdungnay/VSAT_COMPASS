export type SubjectCode = 'MATH' | 'LIT' | 'PHY' | 'CHEM' | 'BIO' | 'HIS' | 'GEO' | 'ENG';

export type ExamStatus = 'DRAFT' | 'COMPOSING' | 'PENDING_REVIEW' | 'PUBLISHED' | 'HIDDEN' | 'ARCHIVED';

export type QuestionStatus = 'DRAFT' | 'PENDING_REVIEW' | 'APPROVED' | 'NEEDS_REVISION' | 'ARCHIVED' | 'PUBLISHED';

export type QuestionType = 'TRUE_FALSE' | 'SINGLE_CHOICE' | 'MATCHING' | 'SHORT_ANSWER';

export type CognitiveLevel = 'RECOGNITION' | 'UNDERSTANDING' | 'APPLICATION' | 'HIGH_APPLICATION';

export type DifficultyLevel = 'EASY' | 'MEDIUM' | 'HARD' | 'VERY_HARD';

export type DeliveryMode = 'PRACTICE' | 'SCHEDULED_MOCK';

export interface ExamItem {
  id: number;
  examCode: string;
  title: string;
  subjectId: number;
  subjectName?: string;
  questionCount: number;
  durationMinutes: number;
  difficulty: DifficultyLevel;
  pricingType: 'FREE' | 'PAID';
  status: ExamStatus;
  tags?: string;
  totalAttempts?: number;
  avgScore?: number;
  lockVersion?: number;
  updatedAt?: string;
}

export interface ExamDetail extends ExamItem {
  description?: string;
  scoringProfileCode?: string;
  deliveryMode?: DeliveryMode;
  startAt?: string;
  endAt?: string;
  gracePeriodMinutes?: number;
  maxAttempts?: number;
  resultPolicy?: string;
  variantsCount?: number;
}

export interface QuestionBankItem {
  id: number;
  questionCode: string;
  subjectCode: string;
  topicName: string;
  questionType: QuestionType;
  cognitiveLevel: CognitiveLevel;
  difficulty: DifficultyLevel;
  questionText: string;
  rawPoints: number;
}

export interface QuestionPickerItem {
  id: number;
  questionCode: string;
  questionTextSnippet: string;
  subjectId: number;
  topicId?: number;
  subtopicId?: number;
  questionType: QuestionType;
  difficulty: DifficultyLevel;
  status: string;
  imageUrl?: string;
}

export interface QuestionGroupItem {
  id: number;
  code?: string;
  subjectId?: number;
  title?: string;
  passageText?: string;
  passageHtml?: string;
  imageUrl?: string;
  audioUrl?: string;
  audioObjectKey?: string;
  audioProtected?: boolean;
  maxPlays?: number;
}

export interface FullQuestionItem {
  id: number;
  questionCode: string;
  subjectId: number;
  subjectName?: string;
  topicId?: number;
  topicName?: string;
  questionGroupId?: number;
  questionGroup?: QuestionGroupItem;
  questionType: QuestionType;
  cognitiveLevel: CognitiveLevel;
  difficulty: DifficultyLevel;
  questionText: string;
  imageUrl?: string;
  audioUrl?: string;
  audioObjectKey?: string;
  maxPlays?: number;
  explanation?: string;
  status: QuestionStatus;
  rawPoints?: number;
  lockVersion?: number;
  updatedAt?: string;
  trueFalseItems?: Array<{ key: string; text: string; isCorrect: boolean }>;
  options?: Array<{ label: string; text: string; isCorrect: boolean }>;
  matchingPairs?: Array<{ left: string; right: string }>;
  shortAnswerKey?: { acceptedAnswer: string; tolerance?: number; unit?: string };
}

export interface ExamVariantItem {
  id: number;
  examId: number;
  variantCode: string;
  randomSeed: string;
  contentHash: string;
  questionCount: number;
  createdAt?: string;
}

export interface BlueprintCellItem {
  id: number;
  topicId: number;
  topicName: string;
  questionType: QuestionType;
  cognitiveLevel: CognitiveLevel;
  difficulty: DifficultyLevel;
  questionCount: number;
}

export interface BlueprintItem {
  id: number;
  code: string;
  name: string;
  subjectId: number;
  subjectCode?: string;
  subjectName?: string;
  totalQuestions: number;
  maxRawScore: number;
  version: number;
  cells: BlueprintCellItem[];
}

export interface OptionItem {
  id: number;
  optionLabel: string;
  optionText: string;
  isCorrect: boolean;
}

export interface ExamQuestionDetail {
  id: number;
  examId: number;
  questionId: number;
  questionOrder: number;
  questionCode: string;
  questionText: string;
  questionType: QuestionType;
  difficulty: DifficultyLevel;
  maxRawScore: number;
  options: OptionItem[];
  status?: QuestionStatus;
}

export interface QuestionImportItem {
  sheetName: string;
  rowNumber: number;
  groupCode?: string;
  groupTitle?: string;
  passageText?: string;
  subjectId?: number;
  subjectCode?: string;
  topicId?: number;
  subtopicId?: number;
  difficulty?: DifficultyLevel;
  questionType?: QuestionType;
  questionText?: string;
  options?: string[];
  correctAnswer?: string;
  explanation?: string;
  tags?: string;
  valid: boolean;
  error?: string;
  audioUrl?: string;
  maxPlays?: number;
}

export interface QuestionImportResult {
  totalRows: number;
  validCount: number;
  errorCount: number;
  importedQuestions: number;
  createdGroups: number;
  dryRun: boolean;
  items: QuestionImportItem[];
  errors: string[];
}

export type ResultReleasePolicy = 'IMMEDIATE' | 'AFTER_WINDOW_CLOSED' | 'IMMEDIATE_FULL' | 'IMMEDIATE_SCORE' | 'AFTER_WINDOW_FULL' | 'AFTER_WINDOW_SCORE' | 'MANUAL';

export interface ExamScheduleItem {
  id: number;
  windowCode: string;
  name: string;
  examId: number;
  examCode: string;
  examTitle: string;
  subjectId: number;
  subjectName: string;
  mode: DeliveryMode;
  startAt: string;
  endAt: string;
  gracePeriodMinutes: number;
  maxAttempts: number;
  resultPolicy: ResultReleasePolicy;
  resultsReleased?: boolean;
  status: 'UPCOMING' | 'RUNNING' | 'CLOSED';
  activeCandidates: number;
  totalSubmissions: number;
}

export interface ScoringProfileItem {
  id: number;
  code: string;
  name: string;
  maxRawScore: number;
  scaledMethod?: string;
  version: number;
  isActive: boolean;
}

export interface ProctoringLogEntry {
  violationType: string;
  details?: string;
  timestamp?: string;
  recordedAt?: string;
}

export interface AdminSessionSummary {
  id: number;
  examId: number;
  examCode?: string;
  examTitle?: string;
  examWindowId?: number | null;
  windowCode?: string | null;
  windowTitle?: string | null;
  userId: number;
  studentName?: string | null;
  studentEmail?: string | null;
  mode: string;
  status: 'IN_PROGRESS' | 'SUBMITTED' | 'ABANDONED' | 'TIMED_OUT' | string;
  variantCode?: string | null;
  rawScore?: number | null;
  maxRawScore?: number | null;
  scorePercentage?: number | null;
  correctCount?: number | null;
  totalQuestions?: number | null;
  answeredCount?: number | null;
  violationCount: number;
  autoSubmittedByProctoring?: boolean;
  timeSpentSeconds?: number | null;
  startedAt?: string | null;
  submittedAt?: string | null;
}

export interface AdminSessionDetail extends AdminSessionSummary {
  proctoringLogs: ProctoringLogEntry[];
  audioPlayCounts: Record<string, number>;
  scoringProfileCode?: string | null;
  deviceType?: string | null;
}

// -------------------------------------------------------------
// V-SAT 2026 Core Specification Constants
// -------------------------------------------------------------

export const VSAT_PARTS = ['TRUE_FALSE', 'SINGLE_CHOICE', 'MATCHING', 'SHORT_ANSWER'] as const;

export const VSAT_PART_COUNTS: Record<QuestionType, number> = {
  TRUE_FALSE: 9,
  SINGLE_CHOICE: 6,
  MATCHING: 5,
  SHORT_ANSWER: 5
};

export const VSAT_TOTAL_QUESTIONS = 25;
export const VSAT_TOTAL_RAW_SCORE = 150.0;
export const VSAT_DEFAULT_SCORING_PROFILE = 'VSAT_2026_DRAFT_SPEC_150';

export function getExpectedVsatDuration(subjectId?: number, subjectName?: string, examCode?: string): number {
  const isMath = subjectId === 1 ||
    Boolean(subjectName && /toán|math/i.test(subjectName)) ||
    Boolean(examCode && /toan|math/i.test(examCode));
  const isLit =
    Boolean(subjectName && /ngữ văn|ngu van|văn học|literature|\blit\b/i.test(subjectName)) ||
    Boolean(examCode && /(?:^|[_-])lit(?:[_-]|$)/i.test(examCode));
  return isMath || isLit ? 90 : 60;
}
