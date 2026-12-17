import React from 'react';
import type { BlueprintItem } from '../../types/exam';

export interface MatrixGeneratorPanelProps {
  blueprints: BlueprintItem[];
  selectedBlueprintId: number;
  variantCount: number;
  maxExposureRate: number;
  isGenerating: boolean;
  matrixResult: string | null;
  onBlueprintChange: (id: number) => void;
  onVariantCountChange: (count: number) => void;
  onMaxExposureRateChange: (rate: number) => void;
  onGenerate: () => void;
}

export const MatrixGeneratorPanel: React.FC<MatrixGeneratorPanelProps> = ({
  blueprints,
  selectedBlueprintId,
  variantCount,
  maxExposureRate,
  isGenerating,
  matrixResult,
  onBlueprintChange,
  onVariantCountChange,
  onMaxExposureRateChange,
  onGenerate
}) => {
  return (
    <div className="bg-surface-container-lowest p-space-lg rounded-xl border border-outline-variant/30 shadow-sm space-y-space-md">
      <div className="flex items-center justify-between border-b border-outline-variant/20 pb-2">
        <div className="space-y-0.5">
          <h3 className="font-headline-sm text-on-surface">
            Cấu hình Sinh đề Tự động theo Ma trận Khảo thí
          </h3>
          <p className="font-body-sm text-outline">
            Bốc ngẫu nhiên câu hỏi theo phân bố chuẩn 3 chiều đảm bảo tính đẳng trị
          </p>
        </div>
        <span className="px-2.5 py-1 rounded-full text-[11px] font-bold bg-primary-fixed text-on-primary-fixed">
          Thuật toán V-SAT Matrix Engine
        </span>
      </div>

      {matrixResult && (
        <div className="p-3 rounded-lg bg-emerald-50 border border-emerald-200 text-emerald-800 text-body-sm flex items-center gap-2">
          <span className="material-symbols-outlined text-[20px] text-emerald-600">
            check_circle
          </span>
          <span>{matrixResult}</span>
        </div>
      )}

      <div className="grid grid-cols-1 md:grid-cols-3 gap-space-md bg-surface-container-low p-space-md rounded-lg">
        <div className="space-y-1">
          <label className="font-label-sm text-outline">Chọn khung Ma trận (Blueprint)</label>
          <select
            value={selectedBlueprintId}
            onChange={(e) => onBlueprintChange(Number(e.target.value))}
            className="w-full h-9 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40"
          >
            {blueprints.map((bp) => (
              <option key={bp.id} value={bp.id}>
                {bp.name}
              </option>
            ))}
          </select>
        </div>

        <div className="space-y-1">
          <label className="font-label-sm text-outline">Số lượng mã đề sinh ra (Variants)</label>
          <input
            type="number"
            min={1}
            max={10}
            value={variantCount}
            onChange={(e) => onVariantCountChange(Number(e.target.value) || 4)}
            className="w-full h-9 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40 font-mono"
          />
        </div>

        <div className="space-y-1">
          <label className="font-label-sm text-outline">
            Tỷ lệ phơi nhiễm tối đa (Exposure Rate)
          </label>
          <input
            type="number"
            min={0.1}
            max={1.0}
            step={0.05}
            value={maxExposureRate}
            onChange={(e) => onMaxExposureRateChange(parseFloat(e.target.value) || 0.3)}
            className="w-full h-9 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40 font-mono"
          />
        </div>
      </div>

      <div className="flex justify-end pt-2">
        <button
          type="button"
          onClick={onGenerate}
          disabled={isGenerating}
          className="px-4 py-2 bg-primary text-on-primary rounded-lg font-label-md font-bold flex items-center gap-2 shadow-sm hover:bg-tertiary transition disabled:opacity-50"
        >
          <span className="material-symbols-outlined text-[18px]">
            {isGenerating ? 'sync' : 'auto_mode'}
          </span>
          <span>
            {isGenerating
              ? 'Đang giải bài toán tối ưu ma trận...'
              : `Sinh đề thi & ${variantCount} mã đề biến thể`}
          </span>
        </button>
      </div>
    </div>
  );
};
