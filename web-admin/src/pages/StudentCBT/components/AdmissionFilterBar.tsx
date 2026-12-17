import React from 'react';
import {
  ADMISSION_COMBOS,
  ADMISSION_SCORE_PRESETS,
  ADMISSION_UNIVERSITIES
} from '../admissionConstants';

export interface AdmissionFilterBarProps {
  totalScore: number;
  selectedCombo: string;
  selectedUni: string;
  showThreeSubjectInputs: boolean;
  subjectScores: [number, number, number];
  loading: boolean;
  onScoreChange: (val: number) => void;
  onPresetScore: (score: number) => void;
  onToggleThreeSubjectInputs: () => void;
  onSubjectScoreChange: (idx: 0 | 1 | 2, val: number) => void;
  onComboChange: (combo: string) => void;
  onUniChange: (uni: string) => void;
  onApplyPredict: () => void;
}

export const AdmissionFilterBar: React.FC<AdmissionFilterBarProps> = ({
  totalScore,
  selectedCombo,
  selectedUni,
  showThreeSubjectInputs,
  subjectScores,
  loading,
  onScoreChange,
  onPresetScore,
  onToggleThreeSubjectInputs,
  onSubjectScoreChange,
  onComboChange,
  onUniChange,
  onApplyPredict
}) => {
  return (
    <div className="grid grid-cols-1 md:grid-cols-12 gap-3 p-4 rounded-xl bg-surface-container-low border border-outline-variant/20">
      {/* Score Input */}
      <div className="md:col-span-4 space-y-1.5">
        <label className="text-xs font-bold text-on-surface flex items-center justify-between">
          <span>Điểm V-SAT 3 môn:</span>
          <span className="text-[10px] text-outline">Thang 450 (150đ × 3)</span>
        </label>
        <div className="relative">
          <input
            type="number"
            min={0}
            max={450}
            step={0.5}
            value={totalScore}
            onChange={(e) => onScoreChange(parseFloat(e.target.value) || 0)}
            className="w-full px-3.5 py-2 rounded-lg border border-outline-variant/50 bg-surface text-on-surface font-mono font-bold text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all"
          />
          <span className="absolute right-3 top-2 text-xs text-outline font-mono">điểm</span>
        </div>
        <div className="flex flex-wrap items-center gap-1.5 pt-1">
          {ADMISSION_SCORE_PRESETS.map((s) => (
            <button
              key={s}
              type="button"
              onClick={() => onPresetScore(s)}
              className={`px-2 py-0.5 rounded text-[10px] font-mono font-semibold border transition-colors ${
                totalScore === s
                  ? 'bg-primary text-on-primary border-primary'
                  : 'bg-surface border-outline-variant/30 text-on-surface-variant hover:bg-surface-container-high'
              }`}
            >
              {s}đ
            </button>
          ))}
          <button
            type="button"
            onClick={onToggleThreeSubjectInputs}
            className="ml-auto px-2 py-0.5 rounded text-[10px] font-semibold border border-primary/30 text-primary hover:bg-primary/5 transition-colors"
          >
            {showThreeSubjectInputs ? 'Ẩn nhập 3 môn' : 'Nhập điểm 3 môn thực tế'}
          </button>
        </div>
        <p className="text-[10px] text-outline leading-snug">
          Thang 450 = tổng điểm 3 môn V-SAT (tối đa 150đ/môn).
        </p>
        {showThreeSubjectInputs && (
          <div className="grid grid-cols-3 gap-1.5 pt-1">
            {([0, 1, 2] as const).map((idx) => (
              <label key={idx} className="block space-y-0.5">
                <span className="text-[10px] font-medium text-on-surface-variant">
                  Môn {idx + 1}
                </span>
                <input
                  type="number"
                  min={0}
                  max={150}
                  step={0.5}
                  value={subjectScores[idx]}
                  onChange={(e) => onSubjectScoreChange(idx, parseFloat(e.target.value) || 0)}
                  className="w-full px-2 py-1 rounded border border-outline-variant/50 bg-surface text-on-surface font-mono font-bold text-xs focus:border-primary outline-none"
                />
              </label>
            ))}
          </div>
        )}
      </div>

      {/* Combo Select */}
      <div className="md:col-span-3 space-y-1.5">
        <label className="text-xs font-bold text-on-surface">Tổ hợp môn:</label>
        <select
          value={selectedCombo}
          onChange={(e) => onComboChange(e.target.value)}
          className="w-full px-3 py-2 rounded-lg border border-outline-variant/50 bg-surface text-on-surface text-xs font-semibold focus:border-primary outline-none transition-all"
        >
          {ADMISSION_COMBOS.map((c) => (
            <option key={c.key} value={c.key}>
              {c.label}
            </option>
          ))}
        </select>
      </div>

      {/* University Select */}
      <div className="md:col-span-3 space-y-1.5">
        <label className="text-xs font-bold text-on-surface">Trường Đại học:</label>
        <select
          value={selectedUni}
          onChange={(e) => onUniChange(e.target.value)}
          className="w-full px-3 py-2 rounded-lg border border-outline-variant/50 bg-surface text-on-surface text-xs font-semibold focus:border-primary outline-none transition-all"
        >
          {ADMISSION_UNIVERSITIES.map((u) => (
            <option key={u.code} value={u.code}>
              {u.name}
            </option>
          ))}
        </select>
      </div>

      {/* Run Button */}
      <div className="md:col-span-2 flex items-end">
        <button
          type="button"
          onClick={onApplyPredict}
          disabled={loading}
          className="w-full py-2 px-3 rounded-lg bg-primary text-on-primary text-xs font-bold hover:bg-primary/90 transition-all flex items-center justify-center gap-1 shadow-sm disabled:opacity-50"
        >
          {loading ? (
            <span className="material-symbols-outlined text-[16px] animate-spin">sync</span>
          ) : (
            <span className="material-symbols-outlined text-[16px]">insights</span>
          )}
          <span>Phân tích</span>
        </button>
      </div>
    </div>
  );
};
