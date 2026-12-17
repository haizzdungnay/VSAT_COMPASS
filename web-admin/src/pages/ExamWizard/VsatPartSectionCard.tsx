import React from 'react';
import type { ExamQuestionDetail, QuestionType, VsatPartSpec } from '../../types/exam';

const PART_STYLES: Record<
  QuestionType,
  {
    container: string;
    badge: string;
    counter: string;
    rowBorder: string;
  }
> = {
  TRUE_FALSE: {
    container: 'border-cyan-200 bg-cyan-50/20',
    badge: 'bg-cyan-100 text-cyan-800',
    counter: 'text-cyan-800',
    rowBorder: 'border-cyan-100'
  },
  SINGLE_CHOICE: {
    container: 'border-sky-200 bg-sky-50/25',
    badge: 'bg-sky-100 text-sky-800',
    counter: 'text-sky-800',
    rowBorder: 'border-sky-100'
  },
  MATCHING: {
    container: 'border-amber-200 bg-amber-50/20',
    badge: 'bg-amber-100 text-amber-800',
    counter: 'text-amber-800',
    rowBorder: 'border-amber-100'
  },
  SHORT_ANSWER: {
    container: 'border-emerald-200 bg-emerald-50/20',
    badge: 'bg-emerald-100 text-emerald-800',
    counter: 'text-emerald-800',
    rowBorder: 'border-emerald-100'
  }
};

export interface VsatPartSectionCardProps {
  part: VsatPartSpec;
  questions: ExamQuestionDetail[];
  onRemoveQuestion: (questionId: number) => void;
}

export const VsatPartSectionCard: React.FC<VsatPartSectionCardProps> = ({
  part,
  questions,
  onRemoveQuestion
}) => {
  const styles = PART_STYLES[part.type];

  return (
    <div className={`rounded-lg border p-3 space-y-2 ${styles.container}`}>
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2 flex-wrap">
          <span className={`px-2 py-0.5 rounded text-[11px] font-bold ${styles.badge}`}>
            Phần {part.roman}: {part.label}
          </span>
          <span className="text-body-sm font-semibold">
            {questions.length} câu hỏi · {(questions.length * part.pointsPerQuestion).toFixed(1)} đ
          </span>
        </div>
        <span className={`font-mono text-[11px] font-bold shrink-0 ${styles.counter}`}>
          {questions.length}/{part.questionCount} câu
        </span>
      </div>

      <div className="text-[11px] text-outline">
        {part.scoringRule} (tối đa {part.totalPoints.toFixed(1)}đ)
      </div>

      {questions.length > 0 && (
        <div className="space-y-1.5 pt-1">
          {questions.map((q) => (
            <div
              key={q.id || q.questionId}
              className={`flex items-center justify-between bg-surface p-2 rounded border text-xs ${styles.rowBorder}`}
            >
              <span className="font-mono text-[11px] font-bold text-primary">{q.questionCode}</span>
              <span className="truncate max-w-[240px] text-on-surface">{q.questionText}</span>
              <button
                type="button"
                onClick={() => onRemoveQuestion(q.questionId || q.id)}
                className="text-red-600 hover:text-red-800 font-bold px-1.5"
                title="Xóa khỏi đề"
              >
                ×
              </button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
