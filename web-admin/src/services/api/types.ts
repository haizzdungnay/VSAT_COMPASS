import type {
  CognitiveLevel,
  DifficultyLevel,
  ExamPricingType,
  ExamStatus,
  ExamVariantItem,
  QuestionStatus,
  QuestionType
} from '../../types/exam';

interface ApiErrorDetail {
  code?: string;
  message?: string;
}

export interface ApiEnvelope<T> {
  success?: boolean;
  data?: T;
  message?: string;
  error?: ApiErrorDetail;
}

export interface RawPagePayload<T> {
  content?: T[];
  totalElements?: number;
  totalPages?: number;
  number?: number;
  size?: number;
}

interface RawAuthUserPayload {
  id: number;
  email: string;
  fullName: string;
  role: string;
  phone?: string | null;
  avatarUrl?: string | null;
  emailVerified?: boolean;
  hasGoogleLinked?: boolean;
}

export interface RawAuthPayload {
  accessToken?: string;
  token?: string;
  refreshToken?: string;
  user?: RawAuthUserPayload;
}

export interface RawHealthPayload {
  status?: string;
}

export interface RawAdminStatsPayload {
  pending_questions?: number;
  pendingQuestions?: number;
  revenue_today?: number;
  revenueToday?: number;
  error_tickets?: number;
  errorTickets?: number;
  total_exams?: number;
  totalExams?: number;
  total_users?: number;
  totalUsers?: number;
  total_sessions_today?: number;
  totalSessionsToday?: number;
  sessions_last_7_days?: unknown[];
  sessionsLast7Days?: unknown[];
}

export interface RawExamPayload {
  id: number;
  examCode?: string;
  title?: string;
  subjectId?: number;
  description?: string;
  questionCount?: number;
  durationMinutes?: number;
  difficulty?: DifficultyLevel;
  pricingType?: ExamPricingType;
  price?: number | string | null;
  status?: ExamStatus;
  tags?: string;
  scoringProfileCode?: string;
  totalAttempts?: number;
  avgScore?: number;
  lockVersion?: number;
  updatedAt?: string;
}

export interface MatrixGenerationResult {
  examId?: number;
  blueprintId?: number;
  selectedQuestions?: number;
  variants?: ExamVariantItem[];
  generationWarnings?: string[];
}

export interface RawOptionPayload {
  id?: number;
  optionLabel?: string;
  label?: string;
  optionText?: string;
  text?: string;
  content?: string;
  isCorrect?: boolean;
  imageUrl?: string | null;
}

export interface RawTrueFalseInputItem {
  key?: string;
  text?: string;
  statement?: string;
  isCorrect?: boolean;
  isTrue?: boolean;
}

export interface RawMatchingPairInputItem {
  left?: string;
  leftItem?: string;
  right?: string;
  rightChoice?: string;
}

interface RawQuestionGroupPayload {
  id?: number;
  code?: string;
  subjectId?: number;
  title?: string;
  passageText?: string;
  passageHtml?: string;
  imageUrl?: string;
  audioUrl?: string;
  audioObjectKey?: string | null;
  audioDurationSec?: number | null;
  audioProtected?: boolean;
  maxPlays?: number;
}

export interface RawQuestionPayload {
  id?: number;
  questionCode?: string;
  subjectId?: number;
  topicId?: number;
  topicName?: string;
  questionGroupId?: number;
  questionGroup?: RawQuestionGroupPayload;
  questionType?: QuestionType;
  cognitiveLevel?: CognitiveLevel;
  difficulty?: DifficultyLevel;
  questionText?: string;
  questionTextSnippet?: string;
  imageUrl?: string | null;
  explanation?: string;
  status?: QuestionStatus;
  rawPoints?: number;
  lockVersion?: number;
  audioUrl?: string;
  audioObjectKey?: string | null;
  audioDurationSec?: number | null;
  maxPlays?: number;
  updatedAt?: string;
  options?: RawOptionPayload[];
  trueFalseItems?: Array<{ key: string; text: string; isCorrect: boolean }>;
  matchingPairs?: Array<{ left: string; right: string }>;
  shortAnswerKey?: { acceptedAnswer: string; tolerance?: number; unit?: string };
}

export interface RawQuestionPickerPayload {
  id: number;
  questionCode?: string;
  questionTextSnippet?: string;
  subjectId: number;
  topicId?: number;
  topicName?: string;
  questionType?: QuestionType;
  difficulty?: DifficultyLevel;
  status?: string;
  imageUrl?: string;
}

export interface QuestionOptionSubmitPayload {
  optionLabel: string;
  optionText: string;
  isCorrect: boolean;
  displayOrder: number;
}

export interface BankQuestionSubmitPayload {
  subjectId?: number;
  topicId?: number;
  difficulty?: DifficultyLevel;
  questionType?: QuestionType;
  cognitiveLevel?: CognitiveLevel;
  questionText?: string;
  imageUrl?: string;
  explanation?: string;
  options: QuestionOptionSubmitPayload[];
  questionGroup?: RawQuestionGroupPayload;
  audioUrl?: string;
  audioObjectKey?: string | null;
  audioDurationSec?: number | null;
  maxPlays?: number;
  lockVersion?: number;
}

export interface RawSubjectItem {
  id: number;
  code: string;
  name: string;
}

export interface RawSubjectTopicPayload {
  id: number | string;
  subjectId?: number | string;
  code?: string;
  name?: string;
}
