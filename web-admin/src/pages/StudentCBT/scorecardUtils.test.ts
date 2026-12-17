import { describe, expect, it } from 'vitest';
import type {
  QuestionAnswerKeyItem,
  StudentQuestionContent,
  StudentQuestionType,
  StudentSessionInfo,
  SubmitAnswerPayload
} from '../../types/student-cbt';
import {
  buildStudentAnswerSummary,
  estimateThreeSubjectScore,
  isQuestionWrong,
  matchesShortAnswer
} from './scorecardUtils';

function makeQuestion(id: number, questionType: StudentQuestionType): StudentQuestionContent {
  return {
    id,
    questionCode: `Q_${id}`,
    content: `Nội dung câu hỏi #${id}`,
    questionType
  };
}

function makeSession(overrides: Partial<StudentSessionInfo> = {}): StudentSessionInfo {
  return {
    id: 1,
    examId: 10,
    mode: 'MOCK_EXAM',
    status: 'SUBMITTED',
    totalQuestions: 25,
    orderedQuestionIds: [],
    ...overrides
  };
}

describe('scorecardUtils', () => {
  describe('isQuestionWrong', () => {
    it('returns false whenever answers are not released or answer key is missing', () => {
      const q = makeQuestion(1, 'SINGLE_CHOICE');
      const keys: QuestionAnswerKeyItem[] = [{ questionId: 1, correctOptionIds: [101] }];
      expect(isQuestionWrong(q, false, keys, {})).toBe(false);
      expect(isQuestionWrong(q, true, [], {})).toBe(false);
    });

    it('evaluates SINGLE_CHOICE for correct selection, wrong selection, unanswered, and empty key', () => {
      const q = makeQuestion(10, 'SINGLE_CHOICE');
      const keys: QuestionAnswerKeyItem[] = [{ questionId: 10, correctOptionIds: [202] }];

      expect(isQuestionWrong(q, true, keys, { 10: { questionId: 10, selectedOptionId: 202 } })).toBe(
        false
      );
      expect(isQuestionWrong(q, true, keys, { 10: { questionId: 10, selectedOptionId: 201 } })).toBe(
        true
      );
      expect(isQuestionWrong(q, true, keys, {})).toBe(true);
      expect(isQuestionWrong(q, true, [{ questionId: 10, correctOptionIds: [] }], {})).toBe(false);
    });

    it('evaluates TRUE_FALSE for all-correct, partial (3/4), missing sub-item, and unanswered', () => {
      const q = makeQuestion(20, 'TRUE_FALSE');
      const keys: QuestionAnswerKeyItem[] = [
        {
          questionId: 20,
          correctTrueFalse: { a: true, b: false, c: true, d: false }
        }
      ];

      expect(
        isQuestionWrong(q, true, keys, {
          20: { questionId: 20, answerPayload: { a: true, b: false, c: true, d: false } }
        })
      ).toBe(false);

      expect(
        isQuestionWrong(q, true, keys, {
          20: { questionId: 20, answerPayload: { a: true, b: false, c: true, d: true } }
        })
      ).toBe(true);

      expect(
        isQuestionWrong(q, true, keys, {
          20: { questionId: 20, answerPayload: { a: true, b: false, c: true } }
        })
      ).toBe(true);

      expect(isQuestionWrong(q, true, keys, {})).toBe(true);
    });

    it('evaluates MATCHING for all-correct pairs, partial mismatch, and unanswered', () => {
      const q = makeQuestion(30, 'MATCHING');
      const keys: QuestionAnswerKeyItem[] = [
        {
          questionId: 30,
          correctMatching: { '1': 'A', '2': 'C', '3': 'E', '4': 'B' }
        }
      ];

      expect(
        isQuestionWrong(q, true, keys, {
          30: { questionId: 30, answerPayload: { '1': 'A', '2': 'C', '3': 'E', '4': 'B' } }
        })
      ).toBe(false);

      expect(
        isQuestionWrong(q, true, keys, {
          30: { questionId: 30, answerPayload: { '1': 'A', '2': 'C', '3': 'E', '4': 'D' } }
        })
      ).toBe(true);

      expect(isQuestionWrong(q, true, keys, {})).toBe(true);
    });

    it('evaluates SHORT_ANSWER with comma/dot decimals, whitespace, case, and multi-answer keys', () => {
      const q = makeQuestion(40, 'SHORT_ANSWER');

      // Vietnamese comma decimal vs dot decimal & trailing zeros
      const decimalKeys: QuestionAnswerKeyItem[] = [
        { questionId: 40, correctShortAnswer: '3.5' }
      ];
      expect(
        isQuestionWrong(q, true, decimalKeys, { 40: { questionId: 40, answerPayload: { value: '3,5' } } })
      ).toBe(false);
      expect(
        isQuestionWrong(q, true, decimalKeys, { 40: { questionId: 40, answerPayload: { value: ' 3.50 ' } } })
      ).toBe(false);
      expect(
        isQuestionWrong(q, true, decimalKeys, { 40: { questionId: 40, answerPayload: { value: '3.6' } } })
      ).toBe(true);

      // Whitespace collapse & case insensitivity
      const textKeys: QuestionAnswerKeyItem[] = [
        { questionId: 40, correctShortAnswer: 'Hà Nội' }
      ];
      expect(
        isQuestionWrong(q, true, textKeys, {
          40: { questionId: 40, answerPayload: { value: '  hà   nội  ' } }
        })
      ).toBe(false);

      // Multi-answer separated by | or ;
      const multiKeys: QuestionAnswerKeyItem[] = [
        { questionId: 40, correctShortAnswer: 'H2O | nước; 18' }
      ];
      expect(
        isQuestionWrong(q, true, multiKeys, { 40: { questionId: 40, answerPayload: { value: 'h2o' } } })
      ).toBe(false);
      expect(
        isQuestionWrong(q, true, multiKeys, { 40: { questionId: 40, answerPayload: { value: 'Nước' } } })
      ).toBe(false);
      expect(
        isQuestionWrong(q, true, multiKeys, { 40: { questionId: 40, answerPayload: { value: 'CO2' } } })
      ).toBe(true);
      expect(isQuestionWrong(q, true, multiKeys, {})).toBe(true);
    });

    it('rejects blank or undefined inputs in matchesShortAnswer even when official key is 0', () => {
      expect(matchesShortAnswer('', '0')).toBe(false);
      expect(matchesShortAnswer('   ', '0')).toBe(false);
      expect(matchesShortAnswer(undefined, '0')).toBe(false);
      expect(matchesShortAnswer('0', '0')).toBe(true);
    });
  });

  describe('buildStudentAnswerSummary', () => {
    it('returns undefined when user answer is missing', () => {
      expect(buildStudentAnswerSummary(makeQuestion(1, 'TRUE_FALSE'), undefined)).toBeUndefined();
    });

    it('formats TRUE_FALSE payload into Vietnamese Đúng/Sai summary and handles empty payload', () => {
      const q = makeQuestion(1, 'TRUE_FALSE');
      const ans: SubmitAnswerPayload = {
        questionId: 1,
        answerPayload: { a: true, b: false }
      };
      expect(buildStudentAnswerSummary(q, ans)).toBe('a=Đúng, b=Sai');
      expect(buildStudentAnswerSummary(q, { questionId: 1, answerPayload: {} })).toBeUndefined();
      expect(buildStudentAnswerSummary(q, { questionId: 1 })).toBeUndefined();
    });

    it('formats MATCHING payload into arrow-paired summary and handles empty payload', () => {
      const q = makeQuestion(2, 'MATCHING');
      expect(
        buildStudentAnswerSummary(q, { questionId: 2, answerPayload: { '1': 'A', '2': 'D' } })
      ).toBe('1->A, 2->D');
      expect(buildStudentAnswerSummary(q, { questionId: 2, answerPayload: {} })).toBeUndefined();
    });

    it('trims SHORT_ANSWER value and returns undefined for blank or SINGLE_CHOICE', () => {
      const sa = makeQuestion(3, 'SHORT_ANSWER');
      expect(buildStudentAnswerSummary(sa, { questionId: 3, answerPayload: { value: '  42,5 ' } })).toBe(
        '42,5'
      );
      expect(buildStudentAnswerSummary(sa, { questionId: 3, answerPayload: { value: '   ' } })).toBeUndefined();

      const sc = makeQuestion(4, 'SINGLE_CHOICE');
      expect(buildStudentAnswerSummary(sc, { questionId: 4, selectedOptionId: 9 })).toBeUndefined();
    });
  });

  describe('estimateThreeSubjectScore', () => {
    it('scales rawScore by 3, rounds to 1 decimal place, and caps at 450', () => {
      expect(estimateThreeSubjectScore(makeSession({ rawScore: 120 }))).toBe(360);
      expect(estimateThreeSubjectScore(makeSession({ rawScore: 125.25 }))).toBe(375.8);
      expect(estimateThreeSubjectScore(makeSession({ rawScore: 150 }))).toBe(450);
      expect(estimateThreeSubjectScore(makeSession({ rawScore: 160 }))).toBe(450);
      expect(estimateThreeSubjectScore(makeSession({ rawScore: 0, score: 8 }))).toBe(0);
    });

    it('falls back to 10-point score scaling when rawScore is absent, or 0 if both are missing', () => {
      expect(estimateThreeSubjectScore(makeSession({ score: 8.0 }))).toBe(360);
      expect(estimateThreeSubjectScore(makeSession({ score: 7.5 }))).toBe(338);
      expect(estimateThreeSubjectScore(makeSession())).toBe(0);
    });
  });
});
