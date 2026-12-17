import React from 'react';
import { VSAT_SPEC, type BlueprintCellItem } from '../../types/exam';
import { getQuestionTypeMeta } from '../../utils/questionLabels';

const BAR_COLORS = [
  'bg-sky-600',
  'bg-emerald-600',
  'bg-amber-600',
  'bg-teal-600',
  'bg-rose-600',
  'bg-slate-600'
];

export interface BlueprintDistributionBarProps {
  cells: BlueprintCellItem[];
  totalQuestions: number;
  totalScore: number;
}

export const BlueprintDistributionBar: React.FC<BlueprintDistributionBarProps> = ({
  cells,
  totalQuestions,
  totalScore
}) => {
  return (
    <div className="bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 space-y-4 shadow-sm">
      <div className="flex flex-wrap justify-between items-center gap-2">
        <h2 className="font-headline-sm text-on-surface">
          Tỷ trọng điểm theo Dạng thức ({cells.length} phần cấu trúc)
        </h2>
        <span className="text-label-sm text-outline">
          Tổng: {totalQuestions} câu ({totalScore.toFixed(1)} điểm)
        </span>
      </div>

      <div className="h-6 w-full rounded-xl overflow-hidden flex shadow-inner border border-outline-variant/20 bg-surface-container">
        {cells.map((cell, idx) => {
          const count = Number(cell.questionCount) || 0;
          const score = count * VSAT_SPEC.pointsPerQuestion;
          const pct = totalScore > 0 ? (score / totalScore) * 100 : 0;
          if (pct <= 0) return null;
          return (
            <div
              key={cell.id || idx}
              className={`${BAR_COLORS[idx % BAR_COLORS.length]} h-full flex items-center justify-center text-white font-mono text-[11px] font-bold truncate px-1`}
              style={{ width: `${pct}%` }}
              title={`${cell.topicName}: ${count} câu (${score}đ — ${pct.toFixed(0)}%)`}
            >
              {pct >= 12 ? `P${idx + 1} (${pct.toFixed(0)}%)` : `${pct.toFixed(0)}%`}
            </div>
          );
        })}
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-4 gap-3 text-body-sm pt-1">
        {cells.map((cell, idx) => {
          const count = Number(cell.questionCount) || 0;
          const score = count * VSAT_SPEC.pointsPerQuestion;
          const qType = getQuestionTypeMeta(cell.questionType);
          return (
            <div key={cell.id || idx} className="flex items-center gap-2">
              <span
                className={`w-3.5 h-3.5 rounded ${BAR_COLORS[idx % BAR_COLORS.length]} flex-shrink-0`}
              />
              <span className="text-on-surface-variant font-medium text-xs">
                Phần {idx + 1} ({qType.shortLabel}): {count} câu ({score}đ)
              </span>
            </div>
          );
        })}
      </div>
    </div>
  );
};
