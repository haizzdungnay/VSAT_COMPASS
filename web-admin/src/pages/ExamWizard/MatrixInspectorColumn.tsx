import React from 'react';
import type { ExamQuestionDetail } from '../../types/exam';
import { VSAT_PART_COUNTS, VSAT_TOTAL_QUESTIONS } from '../../types/exam';

export interface MatrixInspectorColumnProps {
  questions: ExamQuestionDetail[];
}

export const MatrixInspectorColumn: React.FC<MatrixInspectorColumnProps> = ({ questions }) => {
  const totalQuestions = questions.length;
  const totalScore = questions.reduce((sum, q) => sum + (Number(q.maxRawScore) || 6.0), 0);

  const isStructureReady =
    questions.filter((q) => q.questionType === 'TRUE_FALSE').length === VSAT_PART_COUNTS.TRUE_FALSE &&
    questions.filter((q) => q.questionType === 'SINGLE_CHOICE').length ===
      VSAT_PART_COUNTS.SINGLE_CHOICE &&
    questions.filter((q) => q.questionType === 'MATCHING').length === VSAT_PART_COUNTS.MATCHING &&
    questions.filter((q) => q.questionType === 'SHORT_ANSWER').length ===
      VSAT_PART_COUNTS.SHORT_ANSWER;

  const nbCount = questions.filter((q) => q.difficulty === 'EASY').length;
  const thCount = questions.filter((q) => q.difficulty === 'MEDIUM').length;
  const vdCount = questions.filter((q) => q.difficulty === 'HARD').length;
  const vdcCount = questions.filter((q) => q.difficulty === 'VERY_HARD').length;

  return (
    <div className="lg:col-span-3 bg-surface-container-lowest rounded-xl p-space-md border border-outline-variant/30 space-y-3">
      <div className="pb-2 border-b border-outline-variant/20">
        <span className="font-label-md text-on-surface font-bold">Giám định ma trận</span>
      </div>

      <div className="p-3 rounded-lg bg-surface-container-low space-y-2">
        <div className="flex justify-between text-body-sm">
          <span className="text-outline">Tổng số câu:</span>
          <span className="font-bold text-on-surface">
            {totalQuestions} / {VSAT_TOTAL_QUESTIONS}
          </span>
        </div>
        <div className="flex justify-between text-body-sm">
          <span className="text-outline">Tổng điểm thô:</span>
          <span className="font-bold text-emerald-700">{totalScore.toFixed(1)} / 150</span>
        </div>
        <div className="flex justify-between text-body-sm">
          <span className="text-outline">Trạng thái cấu trúc:</span>
          <span className={`font-bold ${isStructureReady ? 'text-emerald-600' : 'text-amber-600'}`}>
            {isStructureReady
              ? 'Đạt chuẩn 9/6/5/5'
              : `Thiếu ${Math.max(0, VSAT_TOTAL_QUESTIONS - totalQuestions)} câu`}
          </span>
        </div>
      </div>

      <div className="space-y-1.5 text-body-sm">
        <div className="font-label-sm uppercase text-outline text-[10px]">
          Độ phủ mức độ nhận thức
        </div>
        <div className="flex items-center justify-between text-[11px]">
          <span>Nhận biết (NB):</span> <span className="font-bold">{nbCount} câu</span>
        </div>
        <div className="flex items-center justify-between text-[11px]">
          <span>Thông hiểu (TH):</span> <span className="font-bold">{thCount} câu</span>
        </div>
        <div className="flex items-center justify-between text-[11px]">
          <span>Vận dụng (VD):</span> <span className="font-bold">{vdCount} câu</span>
        </div>
        <div className="flex items-center justify-between text-[11px]">
          <span>Vận dụng cao (VDC):</span> <span className="font-bold">{vdcCount} câu</span>
        </div>
      </div>
    </div>
  );
};
