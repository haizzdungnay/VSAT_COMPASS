import React from 'react';
import type { ExamVariantItem } from '../../types/exam';

export interface ExamVariantsListCardProps {
  variants: ExamVariantItem[];
  isGenerating: boolean;
  onRegenerate: () => void;
}

export const ExamVariantsListCard: React.FC<ExamVariantsListCardProps> = ({
  variants,
  isGenerating,
  onRegenerate
}) => {
  return (
    <div className="bg-surface-container-lowest rounded-xl p-space-lg border border-outline-variant/30 shadow-sm space-y-3">
      <div className="flex items-center justify-between">
        <div className="font-headline-sm text-on-surface">Danh sách Mã Đề Hoán Vị (Variants)</div>
        <button
          type="button"
          onClick={onRegenerate}
          disabled={isGenerating}
          className="px-3 py-1.5 rounded bg-primary/10 text-primary text-label-sm font-semibold hover:bg-primary/20 transition-colors disabled:opacity-50"
        >
          {isGenerating
            ? 'Đang sinh...'
            : variants.length > 0
              ? 'Sinh lại biến thể'
              : 'Sinh 4 mã đề hoán vị (101–104)'}
        </button>
      </div>

      {variants.length === 0 ? (
        <div className="p-6 rounded-xl border border-dashed border-outline-variant/50 bg-surface-container-low text-center space-y-3">
          <p className="text-body-sm text-outline">
            Đề thi chưa có mã đề hoán vị được lưu trong cơ sở dữ liệu.
          </p>
          <button
            type="button"
            onClick={onRegenerate}
            disabled={isGenerating}
            className="px-4 py-2 rounded-lg bg-primary text-on-primary text-xs font-bold hover:bg-tertiary transition-colors disabled:opacity-50"
          >
            {isGenerating ? 'Đang sinh mã đề...' : 'Sinh 4 mã đề hoán vị (101–104)'}
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          {variants.map((v) => (
            <div
              key={v.variantCode}
              className="p-3 rounded-lg border border-outline-variant/30 bg-surface-container-low flex justify-between items-center"
            >
              <div>
                <div className="font-bold text-primary font-mono text-body-lg">
                  Mã đề {v.variantCode}
                </div>
                <div className="text-[11px] text-outline">
                  {v.questionCount ?? 0} câu · 150 điểm · Hash: {v.contentHash}
                </div>
              </div>
              <span className="px-2 py-0.5 rounded text-[11px] font-bold bg-emerald-100 text-emerald-800">
                Đẳng trị
              </span>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
