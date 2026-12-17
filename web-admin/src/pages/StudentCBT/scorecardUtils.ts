import type {
  QuestionAnswerKeyItem,
  StudentQuestionContent,
  StudentSessionInfo,
  SubmitAnswerPayload
} from '../../types/student-cbt';

export interface AiExplanationState {
  text: string;
  loading: boolean;
}

export interface DrillSelectionState {
  optionId?: number;
  text?: string;
  checked?: boolean;
  correct?: boolean;
}

export function buildStudentAnswerSummary(
  q: StudentQuestionContent,
  userAns?: SubmitAnswerPayload
): string | undefined {
  if (!userAns) return undefined;
  if (q.questionType === 'TRUE_FALSE') {
    const payload = userAns.answerPayload as Record<string, boolean> | undefined;
    if (!payload) return undefined;
    const entries = Object.entries(payload).map(([k, v]) => `${k}=${v ? 'Đúng' : 'Sai'}`);
    return entries.length > 0 ? entries.join(', ') : undefined;
  }
  if (q.questionType === 'MATCHING') {
    const payload = userAns.answerPayload as Record<string, string> | undefined;
    if (!payload) return undefined;
    const entries = Object.entries(payload).map(([k, v]) => `${k}->${v}`);
    return entries.length > 0 ? entries.join(', ') : undefined;
  }
  if (q.questionType === 'SHORT_ANSWER') {
    const val = userAns.answerPayload?.value;
    return typeof val === 'string' && val.trim() ? val.trim() : undefined;
  }
  return undefined;
}

const STRICT_DECIMAL_PATTERN = /^[+-]?(\d+\.?\d*|\.\d+)$/;

function normalizeShortAnswer(raw: string): string {
  return raw.trim().replace(/,/g, '.').replace(/\s+/g, ' ').toLowerCase();
}

export function matchesShortAnswer(
  studentInput: string | undefined,
  officialAnswer: string | undefined
): boolean {
  if (!studentInput || !officialAnswer) return false;
  const normUser = normalizeShortAnswer(studentInput);
  if (!normUser) return false;

  return officialAnswer.split(/[|;]/).some((candidate) => {
    const normCandidate = normalizeShortAnswer(candidate);
    if (!normCandidate) return false;
    if (normUser === normCandidate) return true;
    if (STRICT_DECIMAL_PATTERN.test(normUser) && STRICT_DECIMAL_PATTERN.test(normCandidate)) {
      return Math.abs(Number(normUser) - Number(normCandidate)) < 0.0001;
    }
    return false;
  });
}

export function isQuestionWrong(
  q: StudentQuestionContent,
  isAnswersReleased: boolean,
  answerKeys: QuestionAnswerKeyItem[],
  studentAnswers: Record<number, SubmitAnswerPayload>
): boolean {
  if (!isAnswersReleased) return false;
  const keyInfo = answerKeys.find((k) => k.questionId === q.id);
  if (!keyInfo) return false;
  const userAns = studentAnswers[q.id];

  if (q.questionType === 'SINGLE_CHOICE') {
    if (!keyInfo.correctOptionIds || keyInfo.correctOptionIds.length === 0) return false;
    return !userAns?.selectedOptionId || !keyInfo.correctOptionIds.includes(userAns.selectedOptionId);
  }
  if (q.questionType === 'TRUE_FALSE' && keyInfo.correctTrueFalse) {
    const payload = (userAns?.answerPayload as Record<string, boolean> | undefined) || {};
    return Object.entries(keyInfo.correctTrueFalse).some(([k, v]) => payload[k] !== v);
  }
  if (q.questionType === 'MATCHING' && keyInfo.correctMatching) {
    const payload = (userAns?.answerPayload as Record<string, string> | undefined) || {};
    return Object.entries(keyInfo.correctMatching).some(([k, v]) => payload[k] !== v);
  }
  if (q.questionType === 'SHORT_ANSWER' && keyInfo.correctShortAnswer) {
    const val = typeof userAns?.answerPayload?.value === 'string' ? userAns.answerPayload.value : '';
    return !matchesShortAnswer(val, keyInfo.correctShortAnswer);
  }
  return false;
}

export function estimateThreeSubjectScore(session: StudentSessionInfo): number {
  if (session.rawScore !== undefined && session.rawScore !== null) {
    return Math.min(450, Math.round(session.rawScore * 3 * 10) / 10);
  }
  if (session.score !== undefined && session.score !== null) {
    return Math.round((session.score / 10) * 450);
  }
  return 0;
}
