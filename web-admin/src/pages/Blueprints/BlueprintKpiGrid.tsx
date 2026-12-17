import React from 'react';
import type { BlueprintItem } from '../../types/exam';

export interface BlueprintKpiGridProps {
  blueprint: BlueprintItem;
}

export const BlueprintKpiGrid: React.FC<BlueprintKpiGridProps> = ({ blueprint }) => {
  const durationMinutes =
    blueprint.subjectCode === 'MATH' || blueprint.subjectCode === 'LIT' ? '90' : '60';

  return (
    <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
      <div className="bg-surface-container-lowest p-5 rounded-2xl border border-outline-variant/30 shadow-sm">
        <span className="font-label-sm uppercase text-outline">Tổng số câu hỏi</span>
        <div className="font-headline-lg font-bold text-on-surface mt-1 flex items-baseline gap-1">
          {blueprint.totalQuestions}
          <span className="text-body-sm font-normal text-outline">câu</span>
        </div>
      </div>

      <div className="bg-surface-container-lowest p-5 rounded-2xl border border-outline-variant/30 shadow-sm">
        <span className="font-label-sm uppercase text-outline">Thang điểm tối đa</span>
        <div className="font-headline-lg font-bold text-primary mt-1 flex items-baseline gap-1">
          {blueprint.maxRawScore}
          <span className="text-body-sm font-normal text-outline">điểm thô</span>
        </div>
      </div>

      <div className="bg-surface-container-lowest p-5 rounded-2xl border border-outline-variant/30 shadow-sm">
        <span className="font-label-sm uppercase text-outline">Thời gian làm bài</span>
        <div className="font-headline-lg font-bold text-emerald-700 mt-1 flex items-baseline gap-1">
          {durationMinutes}
          <span className="text-body-sm font-normal text-outline">phút</span>
        </div>
      </div>

      <div className="bg-surface-container-lowest p-5 rounded-2xl border border-outline-variant/30 shadow-sm">
        <span className="font-label-sm uppercase text-outline">Mã định danh khung</span>
        <div className="font-mono text-[13px] font-bold text-on-surface mt-2 truncate">
          {blueprint.code}
        </div>
      </div>
    </div>
  );
};
