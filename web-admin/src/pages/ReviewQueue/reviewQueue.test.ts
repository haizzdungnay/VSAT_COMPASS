import { describe, expect, it } from 'vitest';
import type { FullQuestionItem } from '../../types/exam';
import { filterReviewQuestions, validateReviewAction } from './reviewQueueUtils';

describe('ReviewQueue workflow invariants (production reviewQueueUtils)', () => {
  it('allows APPROVE on PENDING_REVIEW with trimmed or empty comment', () => {
    const withComment = validateReviewAction('APPROVE', 'PENDING_REVIEW', '  Ok  ');
    expect(withComment.allowed).toBe(true);
    expect(withComment.normalizedComment).toBe('Ok');

    const withoutComment = validateReviewAction('APPROVE', 'PENDING_REVIEW');
    expect(withoutComment.allowed).toBe(true);
    expect(withoutComment.normalizedComment).toBeUndefined();
  });

  it('requires non-empty comment for REQUEST_REVISION and REJECT', () => {
    expect(validateReviewAction('REQUEST_REVISION', 'PENDING_REVIEW', '   ').allowed).toBe(false);
    expect(validateReviewAction('REJECT', 'PENDING_REVIEW', '').allowed).toBe(false);
    expect(validateReviewAction('REJECT', 'PENDING_REVIEW', 'Sai đáp án b').allowed).toBe(true);
  });

  it('rejects comments longer than 2000 characters and non-pending questions', () => {
    expect(validateReviewAction('REJECT', 'PENDING_REVIEW', 'a'.repeat(2001)).allowed).toBe(false);
    expect(validateReviewAction('APPROVE', 'APPROVED', 'Great').allowed).toBe(false);
  });

  it('filters questions by status, 8-subject code, question type, and keyword', () => {
    const sample: FullQuestionItem[] = [
      {
        id: 1,
        questionCode: 'Q-MATH-01',
        subjectId: 1,
        questionType: 'SINGLE_CHOICE',
        cognitiveLevel: 'UNDERSTANDING',
        difficulty: 'MEDIUM',
        questionText: 'Tính tích phân f(x)',
        status: 'PENDING_REVIEW',
        rawPoints: 6
      },
      {
        id: 2,
        questionCode: 'Q-ENG-02',
        subjectId: 2,
        questionType: 'TRUE_FALSE',
        cognitiveLevel: 'UNDERSTANDING',
        difficulty: 'EASY',
        questionText: 'Grammar check',
        status: 'APPROVED',
        rawPoints: 6
      },
      {
        id: 7,
        questionCode: 'Q-GEO-07',
        subjectId: 7,
        questionType: 'MATCHING',
        cognitiveLevel: 'APPLICATION',
        difficulty: 'MEDIUM',
        questionText: 'Địa lí kinh tế biển',
        status: 'PENDING_REVIEW',
        rawPoints: 6
      }
    ];

    expect(filterReviewQuestions(sample, { status: 'PENDING_REVIEW' })).toHaveLength(2);
    expect(filterReviewQuestions(sample, { subject: 'GEO' }).map(q => q.id)).toEqual([7]);
    expect(filterReviewQuestions(sample, { search: 'tích phân' }).map(q => q.id)).toEqual([1]);
    expect(filterReviewQuestions(sample, { type: 'TRUE_FALSE' }).map(q => q.id)).toEqual([2]);
  });
});
