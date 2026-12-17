import type { FullQuestionItem, QuestionStatus } from '../../types/exam';
import { SUBJECTS } from '../../services/api';

export type ReviewActionType = 'APPROVE' | 'REQUEST_REVISION' | 'REJECT';

export interface ReviewActionValidationResult {
  allowed: boolean;
  error?: string;
  normalizedComment?: string;
}

export function validateReviewAction(
  action: ReviewActionType,
  status: QuestionStatus,
  comment?: string
): ReviewActionValidationResult {
  if (status !== 'PENDING_REVIEW') {
    return {
      allowed: false,
      error: `Không thể thao tác trên câu hỏi trạng thái ${status}`
    };
  }

  const raw = comment ?? '';
  if (raw.length > 2000) {
    return {
      allowed: false,
      error: 'Nhận xét không được vượt quá 2000 ký tự.'
    };
  }

  const trimmed = raw.trim();
  if (action === 'REQUEST_REVISION' && !trimmed) {
    return {
      allowed: false,
      error: 'Vui lòng nhập nhận xét/yêu cầu sửa đổi (bắt buộc).'
    };
  }
  if (action === 'REJECT' && !trimmed) {
    return {
      allowed: false,
      error: 'Vui lòng nhập lý do từ chối (bắt buộc).'
    };
  }

  return {
    allowed: true,
    normalizedComment: trimmed || undefined
  };
}

export interface ReviewQueueFilterOptions {
  status?: string;
  subject?: string;
  type?: string;
  search?: string;
}

export function filterReviewQuestions(
  questions: FullQuestionItem[],
  filters: ReviewQueueFilterOptions
): FullQuestionItem[] {
  const { status = 'ALL', subject = 'ALL', type = 'ALL', search = '' } = filters;
  const sLow = search.toLowerCase();

  return questions.filter(q => {
    const matchesStatus = status === 'ALL' || q.status === status;
    const matchesSubject =
      subject === 'ALL' ||
      (() => {
        const matchSub = SUBJECTS.find(s => s.code === subject);
        return matchSub ? q.subjectId === matchSub.id : false;
      })();
    const matchesType = type === 'ALL' || q.questionType === type;
    const matchesSearch =
      !search ||
      q.questionCode.toLowerCase().includes(sLow) ||
      q.questionText.toLowerCase().includes(sLow);

    return matchesStatus && matchesSubject && matchesType && matchesSearch;
  });
}
