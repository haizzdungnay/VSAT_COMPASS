import type { StudentQuestionContent, StudentTrueFalseItem } from '../../types/student-cbt';

export interface LocalAnswerState {
  selectedOptionId?: number;
  answerPayload?: Record<string, unknown>;
  bookmarked: boolean;
  isDirty: boolean;
}

export interface ProctoringWarningState {
  isOpen: boolean;
  message: string;
  count: number;
}

export function isLocalAnswerPresent(ans?: LocalAnswerState): boolean {
  if (!ans) return false;
  if (ans.selectedOptionId !== undefined) return true;
  if (ans.answerPayload) {
    if (typeof ans.answerPayload.value === 'string') {
      return ans.answerPayload.value.trim().length > 0;
    }
    return Object.values(ans.answerPayload).some((val) =>
      typeof val === 'string' ? val.trim().length > 0 : val !== undefined && val !== null
    );
  }
  return false;
}

export function getTrueFalseItems(question: StudentQuestionContent): StudentTrueFalseItem[] {
  if (Array.isArray(question.trueFalseItems) && question.trueFalseItems.length > 0) {
    return question.trueFalseItems;
  }
  if (Array.isArray(question.options) && question.options.length > 0) {
    return question.options.map((opt, idx) => ({
      key: (opt.optionLabel || String.fromCharCode(97 + idx)).toLowerCase(),
      text: opt.optionText
    }));
  }
  return [];
}
