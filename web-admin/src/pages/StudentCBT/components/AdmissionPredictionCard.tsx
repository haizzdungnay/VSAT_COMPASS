import React from 'react';
import type { AdmissionPredictionItem } from '../../../types/student-cbt';

export interface AdmissionPredictionCardProps {
  item: AdmissionPredictionItem;
}

export const AdmissionPredictionCard: React.FC<AdmissionPredictionCardProps> = ({ item }) => {
  const isSafe = item.tier === 'SAFE';
  const isFit = item.tier === 'FIT';
  const deltaVal = Number(item.delta ?? 0);
  const deltaPrefix = deltaVal >= 0 ? '+' : '';

  return (
    <div
      className={`p-4 rounded-xl border transition-all flex flex-col justify-between space-y-2.5 ${
        isSafe
          ? 'border-emerald-200 bg-emerald-50/30 hover:border-emerald-400'
          : isFit
            ? 'border-amber-200 bg-amber-50/30 hover:border-amber-400'
            : 'border-rose-200 bg-rose-50/30 hover:border-rose-400'
      }`}
    >
      <div className="space-y-1.5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-1.5">
            <span className="font-mono text-xs font-black px-2 py-0.5 rounded bg-surface border border-outline-variant/40 text-on-surface">
              {item.universityCode}
            </span>
            <span className="text-xs text-on-surface-variant font-semibold truncate max-w-[180px]">
              {item.universityName}
            </span>
          </div>

          <span
            className={`text-[10px] font-bold px-2 py-0.5 rounded-full flex items-center gap-1 ${
              isSafe
                ? 'bg-emerald-100 text-emerald-800'
                : isFit
                  ? 'bg-amber-100 text-amber-800'
                  : 'bg-rose-100 text-rose-800'
            }`}
          >
            <span
              className={`w-1.5 h-1.5 rounded-full ${
                isSafe ? 'bg-emerald-600' : isFit ? 'bg-amber-600' : 'bg-rose-600'
              }`}
            />
            {isSafe ? 'An toàn' : isFit ? 'Phù hợp' : 'Rủi ro'}
          </span>
        </div>

        <h3 className="text-sm font-bold text-on-surface leading-snug line-clamp-1">
          {item.majorName}
        </h3>
        <div className="text-[11px] text-outline flex items-center gap-2">
          <span>
            Mã: <code className="font-mono">{item.majorCode}</code>
          </span>
          <span>•</span>
          <span className="font-semibold text-primary">Tổ hợp {item.subjectCombo}</span>
          <span>•</span>
          <span>Năm {item.year}</span>
        </div>
      </div>

      <div className="pt-2 border-t border-outline-variant/20 flex items-center justify-between text-xs">
        <div>
          <span className="text-[11px] text-outline">Điểm chuẩn: </span>
          <span className="font-mono font-bold text-on-surface">
            {Number(item.cutoffScore ?? 0).toFixed(1)}
          </span>
        </div>

        <div className="flex items-center gap-1 font-mono font-bold text-xs">
          <span className="text-[11px] text-outline font-normal">Chênh lệch:</span>
          <span
            className={
              isSafe ? 'text-emerald-700' : isFit ? 'text-amber-700' : 'text-rose-600'
            }
          >
            {deltaPrefix}
            {deltaVal.toFixed(1)} đ
          </span>
        </div>
      </div>
    </div>
  );
};
