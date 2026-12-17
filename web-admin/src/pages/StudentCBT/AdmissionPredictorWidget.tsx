import React, { useCallback, useEffect, useState } from 'react';
import type {
  AdmissionPredictionItem,
  AdmissionPredictionResponse,
  AdmissionTier
} from '../../types/student-cbt';
import { predictUniversityAdmission } from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';
import { AdmissionFilterBar } from './components/AdmissionFilterBar';
import { AdmissionTierSummaryTabs } from './components/AdmissionTierSummaryTabs';
import { AdmissionPredictionCard } from './components/AdmissionPredictionCard';

interface AdmissionPredictorWidgetProps {
  initialScore?: number;
  initialCombo?: string;
  title?: string;
  subtitle?: string;
  compact?: boolean;
}

export const AdmissionPredictorWidget: React.FC<AdmissionPredictorWidgetProps> = ({
  initialScore = 315,
  initialCombo = 'ALL',
  title = 'Dự đoán Trúng tuyển Đại học (Admission Matching Engine)',
  subtitle = 'Phân tích xác suất trúng tuyển theo chuẩn kỳ thi V-SAT 2026 của HUB, UEL, CTU, UFM, HCMUS, SGU',
  compact = false
}) => {
  const [totalScore, setTotalScore] = useState<number>(initialScore);
  const [selectedCombo, setSelectedCombo] = useState<string>(initialCombo);
  const [selectedUni, setSelectedUni] = useState<string>('ALL');
  const [activeTierTab, setActiveTierTab] = useState<'ALL' | AdmissionTier>('ALL');
  const [showThreeSubjectInputs, setShowThreeSubjectInputs] = useState<boolean>(false);
  const [subjectScores, setSubjectScores] = useState<[number, number, number]>(() => {
    const each = Math.round((initialScore / 3) * 2) / 2;
    const third = Math.round((initialScore - each * 2) * 2) / 2;
    return [each, each, third];
  });
  const [loading, setLoading] = useState<boolean>(false);
  const [data, setData] = useState<AdmissionPredictionResponse | null>(null);
  const [error, setError] = useState<string | null>(null);

  const runPrediction = useCallback(
    async (scoreToPredict: number, comboToPredict: string, uniToPredict: string) => {
      setLoading(true);
      setError(null);
      try {
        const res = await predictUniversityAdmission({
          totalScore: scoreToPredict,
          subjectCombo: comboToPredict !== 'ALL' ? comboToPredict : undefined,
          universityCode: uniToPredict !== 'ALL' ? uniToPredict : undefined
        });
        setData(res);
      } catch (err: unknown) {
        setError(getErrorMessage(err, 'Không thể tải dữ liệu dự đoán điểm chuẩn đại học.'));
      } finally {
        setLoading(false);
      }
    },
    []
  );

  useEffect(() => {
    let isCancelled = false;
    const timer = window.setTimeout(() => {
      setLoading(true);
      predictUniversityAdmission({
        totalScore,
        subjectCombo: selectedCombo !== 'ALL' ? selectedCombo : undefined,
        universityCode: selectedUni !== 'ALL' ? selectedUni : undefined
      })
        .then((res) => {
          if (!isCancelled) {
            setData(res);
            setError(null);
          }
        })
        .catch((err: unknown) => {
          if (!isCancelled) {
            setError(getErrorMessage(err, 'Không thể tải dữ liệu dự đoán điểm chuẩn đại học.'));
          }
        })
        .finally(() => {
          if (!isCancelled) setLoading(false);
        });
    }, 300);
    return () => {
      isCancelled = true;
      window.clearTimeout(timer);
    };
  }, [totalScore, selectedCombo, selectedUni]);

  const handleScoreChange = (val: number) => {
    setTotalScore(Math.max(0, Math.min(450, val)));
  };

  const handleSubjectScoreChange = (idx: 0 | 1 | 2, rawVal: number) => {
    const clamped = Math.max(0, Math.min(150, Number.isNaN(rawVal) ? 0 : rawVal));
    const next: [number, number, number] = [...subjectScores] as [number, number, number];
    next[idx] = clamped;
    setSubjectScores(next);
    setTotalScore(Math.max(0, Math.min(450, next[0] + next[1] + next[2])));
  };

  const handleApplyPredict = () => {
    void runPrediction(totalScore, selectedCombo, selectedUni);
  };

  const uniFilteredItems = (data?.items || []).filter((item) => {
    if (selectedUni === 'ALL') return true;
    return item.universityCode.toUpperCase() === selectedUni.toUpperCase();
  });

  const computedTotalCount = uniFilteredItems.length;
  const computedSafeCount = uniFilteredItems.filter((item) => item.tier === 'SAFE').length;
  const computedFitCount = uniFilteredItems.filter((item) => item.tier === 'FIT').length;
  const computedRiskCount = uniFilteredItems.filter((item) => item.tier === 'RISK').length;

  const filteredItems = uniFilteredItems.filter((item) => {
    if (activeTierTab === 'ALL') return true;
    return item.tier === activeTierTab;
  });

  return (
    <div
      className={`rounded-2xl border border-outline-variant/40 bg-surface-container-lowest shadow-sm space-y-5 ${
        compact ? 'p-4' : 'p-6'
      }`}
    >
      {/* Widget Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-outline-variant/20 pb-4">
        <div className="space-y-1">
          <div className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full bg-primary/10 text-primary text-[11px] font-bold">
            <span className="material-symbols-outlined text-[16px]">school</span>
            <span>HỆ THỐNG DỰ ĐOÁN XÉT TUYỂN V-SAT</span>
          </div>
          <h2 className="font-headline-sm font-bold text-lg md:text-xl text-on-surface">
            {title}
          </h2>
          {subtitle && (
            <p className="text-xs text-on-surface-variant max-w-2xl leading-relaxed">{subtitle}</p>
          )}
        </div>

        <div className="text-right flex sm:flex-col items-center sm:items-end justify-between gap-1">
          <span className="text-[11px] text-outline font-medium">Tổng điểm xét tuyển</span>
          <span className="font-mono tabular-nums text-xl md:text-2xl font-black text-primary">
            {totalScore.toFixed(1)} <span className="text-xs text-outline font-normal">/ 450</span>
          </span>
        </div>
      </div>

      <AdmissionFilterBar
        totalScore={totalScore}
        selectedCombo={selectedCombo}
        selectedUni={selectedUni}
        showThreeSubjectInputs={showThreeSubjectInputs}
        subjectScores={subjectScores}
        loading={loading}
        onScoreChange={handleScoreChange}
        onPresetScore={setTotalScore}
        onToggleThreeSubjectInputs={() => setShowThreeSubjectInputs((prev) => !prev)}
        onSubjectScoreChange={handleSubjectScoreChange}
        onComboChange={setSelectedCombo}
        onUniChange={setSelectedUni}
        onApplyPredict={handleApplyPredict}
      />

      {error && (
        <div className="p-3.5 rounded-xl bg-rose-50 border border-rose-200 flex items-center justify-between gap-3 text-xs text-rose-800">
          <div className="flex items-center gap-2 font-medium">
            <span className="material-symbols-outlined text-[18px] text-rose-600">error</span>
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={handleApplyPredict}
            className="px-3 py-1 rounded-lg bg-rose-600 text-white font-bold hover:bg-rose-700 transition-colors"
          >
            Thử lại
          </button>
        </div>
      )}

      <AdmissionTierSummaryTabs
        activeTierTab={activeTierTab}
        totalCount={computedTotalCount}
        safeCount={computedSafeCount}
        fitCount={computedFitCount}
        riskCount={computedRiskCount}
        onSelectTab={setActiveTierTab}
      />

      {/* Results List */}
      <div className="space-y-3">
        <div className="flex items-center justify-between text-xs text-on-surface-variant font-medium">
          <span>Danh sách ngành xét tuyển ({filteredItems.length} kết quả):</span>
          <span className="text-[11px] text-outline">
            Dữ liệu tham chiếu điểm chuẩn tuyển sinh ĐH 2025
          </span>
        </div>

        {loading ? (
          <div className="p-8 text-center text-outline space-y-2">
            <span className="material-symbols-outlined text-2xl animate-spin text-primary">
              sync
            </span>
            <p className="text-xs">Đang đối chiếu điểm chuẩn với các trường Đại học...</p>
          </div>
        ) : filteredItems.length === 0 ? (
          <div className="p-8 rounded-xl border border-outline-variant/30 text-center text-outline text-xs">
            Không tìm thấy ngành nào phù hợp với bộ lọc đã chọn.
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3 max-h-[460px] overflow-y-auto pr-1">
            {filteredItems.map((item: AdmissionPredictionItem, idx: number) => (
              <AdmissionPredictionCard
                key={item.id || `${item.universityCode}-${item.majorCode}-${item.year}-${idx}`}
                item={item}
              />
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
