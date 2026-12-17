import React from 'react';
import type { AdmissionTier } from '../../../types/student-cbt';

export interface AdmissionTierSummaryTabsProps {
  activeTierTab: 'ALL' | AdmissionTier;
  totalCount: number;
  safeCount: number;
  fitCount: number;
  riskCount: number;
  onSelectTab: (tab: 'ALL' | AdmissionTier) => void;
}

export const AdmissionTierSummaryTabs: React.FC<AdmissionTierSummaryTabsProps> = ({
  activeTierTab,
  totalCount,
  safeCount,
  fitCount,
  riskCount,
  onSelectTab
}) => {
  return (
    <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
      <button
        type="button"
        onClick={() => onSelectTab('ALL')}
        className={`p-3 rounded-xl border text-left transition-all ${
          activeTierTab === 'ALL'
            ? 'border-primary bg-primary/10 ring-1 ring-primary'
            : 'border-outline-variant/30 bg-surface hover:bg-surface-container-high'
        }`}
      >
        <div className="text-[11px] text-outline font-semibold">Tất cả ngành</div>
        <div className="flex items-baseline gap-1 mt-0.5">
          <span className="text-lg font-bold text-on-surface">{totalCount}</span>
          <span className="text-[10px] text-outline">ngành</span>
        </div>
        <div className="text-[10px] text-outline mt-0.5 truncate">Toàn bộ danh mục</div>
      </button>

      {/* Tab 1: SAFE */}
      <button
        type="button"
        onClick={() => onSelectTab('SAFE')}
        className={`p-3 rounded-xl border text-left transition-all ${
          activeTierTab === 'SAFE'
            ? 'border-emerald-500 bg-emerald-50 ring-1 ring-emerald-500 shadow-sm'
            : 'border-emerald-200 bg-emerald-50/50 hover:bg-emerald-50 text-emerald-950'
        }`}
      >
        <div className="flex items-center justify-between">
          <span className="text-[11px] text-emerald-800 font-bold flex items-center gap-1">
            <span className="w-2 h-2 rounded-full bg-emerald-500" />
            An toàn (SAFE)
          </span>
          <span className="material-symbols-outlined text-emerald-600 text-[18px]">verified</span>
        </div>
        <div className="flex items-baseline gap-1 mt-0.5">
          <span className="text-lg font-black text-emerald-700">{safeCount}</span>
          <span className="text-[10px] text-emerald-700">ngành</span>
        </div>
        <div className="text-[10px] text-emerald-800 font-medium mt-0.5">Điểm ≥ Chuẩn + 15đ</div>
      </button>

      {/* Tab 2: FIT */}
      <button
        type="button"
        onClick={() => onSelectTab('FIT')}
        className={`p-3 rounded-xl border text-left transition-all ${
          activeTierTab === 'FIT'
            ? 'border-amber-500 bg-amber-50 ring-1 ring-amber-500 shadow-sm'
            : 'border-amber-200 bg-amber-50/50 hover:bg-amber-50 text-amber-950'
        }`}
      >
        <div className="flex items-center justify-between">
          <span className="text-[11px] text-amber-800 font-bold flex items-center gap-1">
            <span className="w-2 h-2 rounded-full bg-amber-500" />
            Phù hợp (FIT)
          </span>
          <span className="material-symbols-outlined text-amber-600 text-[18px]">balance</span>
        </div>
        <div className="flex items-baseline gap-1 mt-0.5">
          <span className="text-lg font-black text-amber-700">{fitCount}</span>
          <span className="text-[10px] text-amber-700">ngành</span>
        </div>
        <div className="text-[10px] text-amber-800 font-medium mt-0.5">Chuẩn - 10đ đến + 15đ</div>
      </button>

      {/* Tab 3: RISK */}
      <button
        type="button"
        onClick={() => onSelectTab('RISK')}
        className={`p-3 rounded-xl border text-left transition-all ${
          activeTierTab === 'RISK'
            ? 'border-rose-500 bg-rose-50 ring-1 ring-rose-500 shadow-sm'
            : 'border-rose-200 bg-rose-50/50 hover:bg-rose-50 text-rose-950'
        }`}
      >
        <div className="flex items-center justify-between">
          <span className="text-[11px] text-rose-800 font-bold flex items-center gap-1">
            <span className="w-2 h-2 rounded-full bg-rose-500" />
            Rủi ro (RISK)
          </span>
          <span className="material-symbols-outlined text-rose-600 text-[18px]">warning</span>
        </div>
        <div className="flex items-baseline gap-1 mt-0.5">
          <span className="text-lg font-black text-rose-700">{riskCount}</span>
          <span className="text-[10px] text-rose-700">ngành</span>
        </div>
        <div className="text-[10px] text-rose-800 font-medium mt-0.5">Điểm &lt; Chuẩn - 10đ</div>
      </button>
    </div>
  );
};
