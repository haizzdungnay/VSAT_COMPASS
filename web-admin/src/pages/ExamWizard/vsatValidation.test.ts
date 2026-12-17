import { describe, expect, it } from 'vitest';
import type { ExamQuestionDetail, QuestionStatus, QuestionType } from '../../types/exam';
import { evaluateVsatExamValidation } from './vsatValidation';

function buildQuestion(
  index: number,
  questionType: QuestionType,
  overrides: Partial<ExamQuestionDetail> = {}
): ExamQuestionDetail {
  return {
    id: index + 1,
    examId: 100,
    questionId: 1000 + index + 1,
    questionOrder: index + 1,
    questionCode: `VSAT_Q_${index + 1}`,
    questionText: `Câu hỏi số ${index + 1}`,
    questionType,
    difficulty: 'MEDIUM',
    maxRawScore: 6.0,
    options: [],
    status: 'APPROVED',
    ...overrides
  };
}

function buildValidVsat25Questions(): ExamQuestionDetail[] {
  const types: QuestionType[] = [
    ...Array<QuestionType>(9).fill('TRUE_FALSE'),
    ...Array<QuestionType>(6).fill('SINGLE_CHOICE'),
    ...Array<QuestionType>(5).fill('MATCHING'),
    ...Array<QuestionType>(5).fill('SHORT_ANSWER')
  ];
  return types.map((type, idx) => buildQuestion(idx, type));
}

describe('evaluateVsatExamValidation (V-SAT 2026 25-question / 150-point spec)', () => {
  it('passes all 7 criteria for a valid Math 90-minute exam with 9 TF + 6 SC + 5 MATCH + 5 SA', () => {
    const questions = buildValidVsat25Questions();
    const report = evaluateVsatExamValidation(
      { subjectId: 1, subjectName: 'Toán học', examCode: 'VSAT_MATH_01', durationMinutes: 90 },
      questions
    );

    expect(report.allPassed).toBe(true);
    expect(report.failedCriteria).toHaveLength(0);
    expect(report.totalQuestions).toBe(25);
    expect(report.totalRawScore).toBe(150);
    expect(report.expectedDuration).toBe(90);
    expect(report.counts).toEqual({
      TRUE_FALSE: 9,
      SINGLE_CHOICE: 6,
      MATCHING: 5,
      SHORT_ANSWER: 5
    });
    expect(report.isStructureAndDurationValid).toBe(true);
  });

  it('passes for English 60-minute exam and Literature 90-minute exam, and accepts PUBLISHED status', () => {
    const questions = buildValidVsat25Questions().map((q, idx) =>
      idx === 0 ? { ...q, status: 'PUBLISHED' as QuestionStatus } : q
    );

    const engReport = evaluateVsatExamValidation(
      { subjectId: 2, subjectName: 'Tiếng Anh', examCode: 'VSAT_ENG_01', durationMinutes: 60 },
      questions
    );
    expect(engReport.allPassed).toBe(true);
    expect(engReport.expectedDuration).toBe(60);

    const litReport = evaluateVsatExamValidation(
      { subjectId: 8, subjectName: 'Ngữ văn', examCode: 'VSAT_LIT_01', durationMinutes: 90 },
      questions
    );
    expect(litReport.allPassed).toBe(true);
    expect(litReport.expectedDuration).toBe(90);
  });

  it('fails count, structure, and score criteria when question count is under or over 25', () => {
    const shortList = buildValidVsat25Questions().slice(0, 24);
    const shortReport = evaluateVsatExamValidation(
      { subjectId: 1, subjectName: 'Toán học', examCode: 'VSAT_MATH_02', durationMinutes: 90 },
      shortList
    );

    expect(shortReport.allPassed).toBe(false);
    expect(shortReport.isCountValid).toBe(false);
    expect(shortReport.isStructureValid).toBe(false);
    expect(shortReport.isScoreValid).toBe(false);
    expect(shortReport.failedCriteria.map((c) => c.id)).toContain('count');

    const extraList = [...buildValidVsat25Questions(), buildQuestion(25, 'SHORT_ANSWER')];
    const extraReport = evaluateVsatExamValidation(
      { subjectId: 1, subjectName: 'Toán học', examCode: 'VSAT_MATH_03', durationMinutes: 90 },
      extraList
    );
    expect(extraReport.isCountValid).toBe(false);
    expect(extraReport.totalQuestions).toBe(26);
  });

  it('fails structure criterion when count is 25 but part mix deviates from 9/6/5/5', () => {
    const badMix = buildValidVsat25Questions();
    // Replace 1 SINGLE_CHOICE (index 9) with TRUE_FALSE -> 10/5/5/5
    badMix[9] = { ...badMix[9], questionType: 'TRUE_FALSE' };

    const report = evaluateVsatExamValidation(
      { subjectId: 2, subjectName: 'Tiếng Anh', examCode: 'VSAT_ENG_02', durationMinutes: 60 },
      badMix
    );

    expect(report.isCountValid).toBe(true);
    expect(report.isStructureValid).toBe(false);
    expect(report.isOrderValid).toBe(true);
    expect(report.isStructureAndDurationValid).toBe(false);
    expect(report.failedCriteria.map((c) => c.id)).toEqual(['structure']);
  });

  it('fails order criterion when 9/6/5/5 counts are valid but sections appear out of order', () => {
    const outOfOrder = buildValidVsat25Questions();
    // Swap last TRUE_FALSE (index 8) with first SINGLE_CHOICE (index 9)
    const temp = outOfOrder[8];
    outOfOrder[8] = outOfOrder[9];
    outOfOrder[9] = temp;

    const report = evaluateVsatExamValidation(
      { subjectId: 1, subjectName: 'Toán học', examCode: 'VSAT_MATH_04', durationMinutes: 90 },
      outOfOrder
    );

    expect(report.isCountValid).toBe(true);
    expect(report.isStructureValid).toBe(true);
    expect(report.isOrderValid).toBe(false);
    expect(report.allPassed).toBe(false);
    expect(report.failedCriteria.map((c) => c.id)).toEqual(['order']);
  });

  it('fails unique criterion when duplicate questionIds exist in the 25 questions', () => {
    const duplicated = buildValidVsat25Questions();
    duplicated[1] = { ...duplicated[1], questionId: duplicated[0].questionId };

    const report = evaluateVsatExamValidation(
      { subjectId: 3, subjectName: 'Vật lí', examCode: 'VSAT_PHY_01', durationMinutes: 60 },
      duplicated
    );

    expect(report.isUnique).toBe(false);
    expect(report.allPassed).toBe(false);
    expect(report.failedCriteria.map((c) => c.id)).toEqual(['unique']);
  });

  it.each<QuestionStatus>(['DRAFT', 'PENDING_REVIEW', 'NEEDS_REVISION', 'ARCHIVED'])(
    'fails status criterion when any question has unapproved status %s',
    (badStatus) => {
      const questions = buildValidVsat25Questions();
      questions[14] = { ...questions[14], status: badStatus };

      const report = evaluateVsatExamValidation(
        { subjectId: 4, subjectName: 'Hóa học', examCode: 'VSAT_CHEM_01', durationMinutes: 60 },
        questions
      );

      expect(report.isStatusValid).toBe(false);
      expect(report.allPassed).toBe(false);
      expect(report.failedCriteria.map((c) => c.id)).toEqual(['status']);
    }
  );

  it('fails duration criterion when Math has 60m or English has 90m', () => {
    const questions = buildValidVsat25Questions();

    const mathWrong = evaluateVsatExamValidation(
      { subjectId: 1, subjectName: 'Toán học', examCode: 'VSAT_MATH_05', durationMinutes: 60 },
      questions
    );
    expect(mathWrong.isDurationValid).toBe(false);
    expect(mathWrong.expectedDuration).toBe(90);
    expect(mathWrong.isStructureAndDurationValid).toBe(false);
    expect(mathWrong.failedCriteria.map((c) => c.id)).toEqual(['duration']);

    const engWrong = evaluateVsatExamValidation(
      { subjectId: 2, subjectName: 'Tiếng Anh', examCode: 'VSAT_ENG_05', durationMinutes: 90 },
      questions
    );
    expect(engWrong.isDurationValid).toBe(false);
    expect(engWrong.expectedDuration).toBe(60);
    expect(engWrong.failedCriteria.map((c) => c.id)).toEqual(['duration']);
  });

  it('fails score criterion when total raw points deviate from 150', () => {
    const questions = buildValidVsat25Questions();
    questions[24] = { ...questions[24], maxRawScore: 4.0 };

    const report = evaluateVsatExamValidation(
      { subjectId: 1, subjectName: 'Toán học', examCode: 'VSAT_MATH_06', durationMinutes: 90 },
      questions
    );

    expect(report.totalRawScore).toBe(148);
    expect(report.isScoreValid).toBe(false);
    expect(report.allPassed).toBe(false);
    expect(report.failedCriteria.map((c) => c.id)).toEqual(['score']);
  });
});
