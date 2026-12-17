import React from 'react';

export interface ProctoringModeBarProps {
  enabled: boolean;
  onToggle: () => void;
}

export const ProctoringModeBar: React.FC<ProctoringModeBarProps> = ({ enabled, onToggle }) => {
  return (
    <div
      className={`p-4 rounded-xl border transition-all flex flex-col sm:flex-row sm:items-center justify-between gap-3 ${
        enabled
          ? 'bg-rose-50/80 border-rose-300 text-rose-950 shadow-sm'
          : 'bg-surface-container-lowest border-outline-variant/30 text-on-surface'
      }`}
    >
      <div className="flex items-center gap-3">
        <div
          className={`w-10 h-10 rounded-xl flex items-center justify-center flex-shrink-0 ${
            enabled ? 'bg-rose-600 text-white' : 'bg-surface-container-high text-outline'
          }`}
        >
          <span className="material-symbols-outlined text-[22px]">
            {enabled ? 'security' : 'shield'}
          </span>
        </div>
        <div className="space-y-0.5">
          <div className="flex items-center gap-2 flex-wrap">
            <span className="font-bold text-sm">
              Chế độ Giám sát Thi Chống Gian lận (Proctoring Mode)
            </span>
            {enabled && (
              <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-rose-200 text-rose-800">
                ĐANG BẬT
              </span>
            )}
          </div>
          <p className="text-xs text-on-surface-variant">
            Bắt buộc toàn màn hình, ghi nhận vi phạm khi chuyển tab hoặc mất tiêu điểm, tự động nộp
            bài khi vi phạm 3 lần.
          </p>
        </div>
      </div>

      <button
        type="button"
        onClick={onToggle}
        className={`px-4 py-2 rounded-xl text-xs font-bold transition-all flex items-center gap-2 flex-shrink-0 ${
          enabled
            ? 'bg-rose-600 text-white hover:bg-rose-700 shadow-sm'
            : 'bg-surface-container-high text-on-surface hover:bg-surface-container-highest border border-outline-variant/40'
        }`}
      >
        <span className="material-symbols-outlined text-[18px]">
          {enabled ? 'check_circle' : 'toggle_off'}
        </span>
        <span>{enabled ? 'Giám sát: BẬT' : 'Bật chế độ Giám sát'}</span>
      </button>
    </div>
  );
};
