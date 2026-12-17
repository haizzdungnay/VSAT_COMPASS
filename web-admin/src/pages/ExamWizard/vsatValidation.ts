import type { ExamDetail, ExamQuestionDetail, QuestionType } from '../../types/exam';
import {
  VSAT_PART_COUNTS,
  VSAT_TOTAL_QUESTIONS,
  VSAT_TOTAL_RAW_SCORE,
  getExpectedVsatDuration
} from '../../types/exam';

const VSAT_PART_ORDER: Record<QuestionType, number> = {
  TRUE_FALSE: 0,
  SINGLE_CHOICE: 1,
  MATCHING: 2,
  SHORT_ANSWER: 3
};

export interface VsatValidationCriterion {
  id: string;
  label: string;
  ok: boolean;
  reason: string;
}

export interface VsatExamValidationReport {
  counts: Record<QuestionType, number>;
  totalQuestions: number;
  totalRawScore: number;
  expectedDuration: number;
  isCountValid: boolean;
  isStructureValid: boolean;
  isOrderValid: boolean;
  isDurationValid: boolean;
  isScoreValid: boolean;
  isStatusValid: boolean;
  isUnique: boolean;
  isStructureAndDurationValid: boolean;
  criteria: VsatValidationCriterion[];
  failedCriteria: VsatValidationCriterion[];
  allPassed: boolean;
}

export function evaluateVsatExamValidation(
  exam: Pick<ExamDetail, 'subjectId' | 'subjectName' | 'examCode' | 'durationMinutes'>,
  questions: ExamQuestionDetail[]
): VsatExamValidationReport {
  const counts: Record<QuestionType, number> = {
    TRUE_FALSE: 0,
    SINGLE_CHOICE: 0,
    MATCHING: 0,
    SHORT_ANSWER: 0
  };

  for (const q of questions) {
    if (q.questionType in counts) {
      counts[q.questionType] += 1;
    }
  }

  const totalQuestions = questions.length;
  const isCountValid = totalQuestions === VSAT_TOTAL_QUESTIONS;
  const isStructureValid =
    isCountValid &&
    counts.TRUE_FALSE === VSAT_PART_COUNTS.TRUE_FALSE &&
    counts.SINGLE_CHOICE === VSAT_PART_COUNTS.SINGLE_CHOICE &&
    counts.MATCHING === VSAT_PART_COUNTS.MATCHING &&
    counts.SHORT_ANSWER === VSAT_PART_COUNTS.SHORT_ANSWER;

  const partIndices = questions.map((q) => VSAT_PART_ORDER[q.questionType] ?? -1);
  const isOrderValid =
    isCountValid &&
    partIndices.every((idx, i) => idx >= 0 && (i === 0 || idx >= partIndices[i - 1]));

  const expectedDuration = getExpectedVsatDuration(
    exam.subjectId,
    exam.subjectName,
    exam.examCode
  );
  const isDurationValid = exam.durationMinutes === expectedDuration;

  const totalRawScore = questions.reduce((sum, q) => sum + (Number(q.maxRawScore) || 6.0), 0);
  const isScoreValid = isCountValid && Math.abs(totalRawScore - VSAT_TOTAL_RAW_SCORE) < 0.1;

  const isStatusValid =
    isCountValid &&
    questions.every((q) => !q.status || q.status === 'APPROVED' || q.status === 'PUBLISHED');

  const uniqueIds = new Set(questions.map((q) => q.questionId || q.id));
  const isUnique = isCountValid && uniqueIds.size === VSAT_TOTAL_QUESTIONS;

  const criteria: VsatValidationCriterion[] = [
    {
      id: 'count',
      label: `Số lượng câu hỏi: ${isCountValid ? 'Đủ 25 câu' : `${totalQuestions}/25 câu`}`,
      ok: isCountValid,
      reason: `Chưa đủ 25 câu (hiện có ${totalQuestions}/25 câu)`
    },
    {
      id: 'structure',
      label: `Cấu trúc tỷ lệ 9/6/5/5 (9 Đ/S, 6 Trắc nghiệm, 5 Ghép hợp, 5 Điền số): ${
        isStructureValid
          ? 'Đạt chuẩn'
          : `Chưa đạt (${counts.TRUE_FALSE} Đ/S, ${counts.SINGLE_CHOICE} TN, ${counts.MATCHING} Ghép, ${counts.SHORT_ANSWER} Điền)`
      }`,
      ok: isStructureValid,
      reason: `Cấu trúc chưa đạt chuẩn 9/6/5/5 (hiện có ${counts.TRUE_FALSE}/${counts.SINGLE_CHOICE}/${counts.MATCHING}/${counts.SHORT_ANSWER})`
    },
    {
      id: 'order',
      label: `Thứ tự các phần (Phần I Đ/S → Phần II Trắc nghiệm → Phần III Ghép hợp → Phần IV Điền số): ${
        isOrderValid ? 'Đúng thứ tự' : 'Sai thứ tự phần'
      }`,
      ok: isOrderValid,
      reason:
        'Thứ tự các phần chưa đúng chuẩn (Phần I Đ/S → Phần II TN → Phần III Ghép → Phần IV Điền)'
    },
    {
      id: 'duration',
      label: `Thời lượng làm bài: ${exam.durationMinutes} phút (${
        isDurationValid ? 'Đúng chuẩn' : `Chưa đúng, môn này chuẩn ${expectedDuration} phút`
      })`,
      ok: isDurationValid,
      reason: `Thời lượng ${exam.durationMinutes} phút chưa đúng chuẩn (${expectedDuration} phút)`
    },
    {
      id: 'score',
      label: `Tổng điểm thô: ${
        isScoreValid ? 'Chuẩn 150 điểm' : `${totalRawScore.toFixed(1)} / 150 điểm`
      }`,
      ok: isScoreValid,
      reason: `Tổng điểm thô ${totalRawScore.toFixed(1)}đ chưa đạt 150 điểm`
    },
    {
      id: 'status',
      label: `100% câu hỏi trạng thái APPROVED: ${
        isStatusValid ? 'Đạt chuẩn' : 'Có câu chưa duyệt hoặc thiếu câu'
      }`,
      ok: isStatusValid,
      reason: 'Có câu hỏi chưa ở trạng thái duyệt APPROVED'
    },
    {
      id: 'unique',
      label: `Không có câu hỏi trùng lặp: ${
        isUnique ? 'Đạt chuẩn' : 'Có câu trùng lặp hoặc thiếu câu'
      }`,
      ok: isUnique,
      reason: 'Có câu hỏi bị trùng lặp'
    }
  ];

  const failedCriteria = criteria.filter((c) => !c.ok);

  return {
    counts,
    totalQuestions,
    totalRawScore,
    expectedDuration,
    isCountValid,
    isStructureValid,
    isOrderValid,
    isDurationValid,
    isScoreValid,
    isStatusValid,
    isUnique,
    isStructureAndDurationValid: isStructureValid && isDurationValid,
    criteria,
    failedCriteria,
    allPassed: failedCriteria.length === 0
  };
}
