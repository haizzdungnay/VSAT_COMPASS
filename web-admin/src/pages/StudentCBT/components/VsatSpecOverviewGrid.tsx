import React from 'react';
import { VSAT_SPEC, type QuestionType } from '../../../types/exam';

function getPartIcon(type: QuestionType): string {
  switch (type) {
    case 'TRUE_FALSE':
      return 'check_circle';
    case 'SINGLE_CHOICE':
      return 'format_list_bulleted';
    case 'MATCHING':
      return 'sync_alt';
    case 'SHORT_ANSWER':
    default:
      return 'edit_note';
  }
}

export const VsatSpecOverviewGrid: React.FC = () => {
  return (
    <div className="space-y-3">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
        <div className="text-xs font-bold uppercase tracking-wider text-primary flex items-center gap-1.5">
          <span className="material-symbols-outlined text-[18px]">verified</span>
          <span>
            Cấu trúc đề thi chuẩn V-SAT 2026 (4 phần — {VSAT_SPEC.totalQuestions} câu —{' '}
            {VSAT_SPEC.maxRawScore} điểm thô)
          </span>
        </div>
        <span className="text-xs text-outline font-medium">
          Thời gian làm bài chuẩn: Toán học &amp; Ngữ văn 90 phút; Vật lí, Hóa học, Sinh học, Lịch
          sử, Địa lí, Tiếng Anh 60 phút
        </span>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {VSAT_SPEC.parts.map((part) => (
          <div
            key={part.type}
            className="p-4 rounded-xl bg-surface-container-lowest border border-outline-variant/30 space-y-2 shadow-sm flex flex-col justify-between"
          >
            <div className="space-y-2">
              <div className="flex items-center gap-2 text-primary font-bold text-sm">
                <span className="material-symbols-outlined text-[20px]">
                  {getPartIcon(part.type)}
                </span>
                <span>
                  Phần {part.roman}: {part.shortLabel}
                </span>
              </div>
              <p className="text-xs text-on-surface-variant leading-relaxed">
                {part.questionCount} câu ({part.pointsPerQuestion.toFixed(1)}đ/câu).{' '}
                {part.scoringRule}
              </p>
            </div>
            <div className="text-[11px] font-semibold text-primary pt-2 border-t border-outline-variant/20">
              {part.questionCount} câu • Tối đa {part.totalPoints} điểm
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};
