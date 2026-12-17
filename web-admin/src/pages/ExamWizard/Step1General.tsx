import React, { useState, useEffect } from 'react';
import type { DifficultyLevel, ExamDetail, ExamPricingType, ScoringProfileItem } from '../../types/exam';
import { getExpectedVsatDuration } from '../../types/exam';
import { SUBJECTS, fetchSubjects, fetchScoringProfiles } from '../../services/api';

interface Step1Props {
  exam: ExamDetail;
  onChange: (updated: Partial<ExamDetail>) => void;
}

export const Step1General: React.FC<Step1Props> = ({ exam, onChange }) => {
  const [startAt, setStartAt] = useState<string>(exam.startAt || '2026-10-20T08:00');
  const [endAt, setEndAt] = useState<string>(exam.endAt || '2026-10-20T09:30');
  const [gracePeriod, setGracePeriod] = useState<number>(exam.gracePeriodMinutes ?? 15);
  const [subjects, setSubjects] = useState<Array<{ id: number; code: string; name: string }>>(SUBJECTS);
  const [scoringProfiles, setScoringProfiles] = useState<ScoringProfileItem[]>([]);
  const [metaError, setMetaError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    Promise.all([fetchSubjects(), fetchScoringProfiles()])
      .then(([subs, profiles]) => {
        if (!active) return;
        if (subs.length > 0) {
          setSubjects(subs);
        }
        setScoringProfiles(profiles);
        setMetaError(null);
      })
      .catch((err: unknown) => {
        if (!active) return;
        setMetaError(err instanceof Error ? err.message : 'Không thể tải danh mục môn học và quy chuẩn chấm điểm.');
      });
    return () => {
      active = false;
    };
  }, []);
  return (
    <div className="space-y-space-lg">
      <div className="bg-surface-container-lowest p-space-lg rounded-xl border border-outline-variant/30 shadow-sm space-y-space-md">
        <div className="border-b border-outline-variant/20 pb-space-sm flex items-center justify-between">
          <div className="flex items-center gap-space-sm">
            <span className="material-symbols-outlined text-primary text-[22px]">tune</span>
            <h2 className="font-headline-sm text-on-surface">1. Thông tin chung & Quy chuẩn đề thi</h2>
          </div>
          <span className="px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-primary-fixed text-on-primary-fixed">
            Quy chuẩn V-SAT 2026
          </span>
        </div>

        {metaError && (
          <div className="p-3 rounded-lg bg-rose-50 border border-rose-200 text-rose-700 text-xs font-medium flex items-center gap-2">
            <span className="material-symbols-outlined text-[18px]">error</span>
            <span>{metaError}</span>
          </div>
        )}

        <div className="grid grid-cols-1 md:grid-cols-2 gap-space-md">
          <div className="space-y-1">
            <label className="font-label-md text-on-surface">Tên đề thi *</label>
            <input
              type="text"
              value={exam.title}
              onChange={(e) => onChange({ title: e.target.value })}
              placeholder="VD: Đề thi thử V-SAT Toán học - Khóa 2026 số 01"
              className="w-full h-10 px-3 text-body-md bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
            />
          </div>

          <div className="space-y-1">
            <label className="font-label-md text-on-surface">Mã đề (Exam Code) *</label>
            <input
              type="text"
              value={exam.examCode}
              onChange={(e) => onChange({ examCode: e.target.value })}
              placeholder="VD: VSAT_2026_TOAN_MOCK_01"
              className="w-full h-10 px-3 text-body-md font-mono bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
            />
          </div>

          <div className="space-y-1">
            <label className="font-label-md text-on-surface">Môn thi *</label>
            <select
              value={exam.subjectId}
              onChange={(e) => {
                const subId = Number(e.target.value);
                const match = subjects.find(s => s.id === subId);
                const duration = getExpectedVsatDuration(subId, match?.name, match?.code);
                onChange({
                  subjectId: subId,
                  durationMinutes: duration,
                  subjectName: match ? match.name : `Môn #${subId}`
                });
              }}
              className="w-full h-10 px-3 text-body-md bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
            >
              {subjects.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name} (Chuẩn {getExpectedVsatDuration(s.id, s.name, s.code)} phút, 25 câu)
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1">
            <label className="font-label-md text-on-surface">Quy chuẩn chấm điểm (Scoring Profile)</label>
            <select
              aria-label="Quy chuẩn chấm điểm"
              value={exam.scoringProfileCode || scoringProfiles[0]?.code || 'VSAT_2026_DRAFT_SPEC_150'}
              onChange={(e) => onChange({ scoringProfileCode: e.target.value })}
              className="w-full h-10 px-3 text-body-md bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
            >
              {scoringProfiles.length > 0 ? (
                scoringProfiles.map(sp => (
                  <option key={sp.id} value={sp.code}>
                    {sp.name} ({sp.code} · {sp.maxRawScore}đ)
                  </option>
                ))
              ) : (
                <option value="VSAT_2026_DRAFT_SPEC_150">
                  Quy chuẩn khảo sát V-SAT 2026 (VSAT_2026_DRAFT_SPEC_150 · 150đ)
                </option>
              )}
            </select>
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-space-md">
          <div className="space-y-1">
            <label className="font-label-md text-on-surface">Độ khó đề thi *</label>
            <select
              value={exam.difficulty || 'MEDIUM'}
              onChange={(e) => onChange({ difficulty: e.target.value as DifficultyLevel })}
              className="w-full h-10 px-3 text-body-md bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
            >
              <option value="EASY">Dễ</option>
              <option value="MEDIUM">Trung bình</option>
              <option value="HARD">Khó</option>
              <option value="VERY_HARD">Rất khó</option>
            </select>
          </div>

          <div className="space-y-1">
            <label className="font-label-md text-on-surface">Loại thương mại (Pricing Type) *</label>
            <select
              value={exam.pricingType || 'FREE'}
              onChange={(e) => {
                const nextType = e.target.value as ExamPricingType;
                onChange({
                  pricingType: nextType,
                  price: nextType === 'FREE' ? 0 : (exam.price && exam.price > 0 ? exam.price : 29000)
                });
              }}
              className="w-full h-10 px-3 text-body-md bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
            >
              <option value="FREE">Miễn phí (FREE)</option>
              <option value="PAID">Bán lẻ qua VietQR (PAID)</option>
              <option value="PACKAGE">Chỉ mở theo Gói VIP (PACKAGE)</option>
            </select>
          </div>

          <div className="space-y-1">
            <label className="font-label-md text-on-surface">Giá đề lẻ (VNĐ)</label>
            <input
              type="number"
              min={0}
              step={1000}
              disabled={(exam.pricingType || 'FREE') === 'FREE'}
              value={(exam.pricingType || 'FREE') === 'FREE' ? 0 : (exam.price ?? 0)}
              onChange={(e) => onChange({ price: Math.max(0, Number(e.target.value) || 0) })}
              className="w-full h-10 px-3 text-body-md font-mono bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary disabled:opacity-50"
            />
          </div>
        </div>

        <div className="space-y-1">
          <label className="font-label-md text-on-surface">Mô tả đề thi</label>
          <textarea
            rows={2}
            value={exam.description || ''}
            onChange={(e) => onChange({ description: e.target.value })}
            placeholder="Mô tả mục tiêu kiểm tra, phạm vi kiến thức chuyên sâu..."
            className="w-full p-3 text-body-md bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
          />
        </div>
      </div>

      {/* Cấu hình thời gian & Ca thi */}
      <div className="bg-surface-container-lowest p-space-lg rounded-xl border border-outline-variant/30 shadow-sm space-y-space-md">
        <div className="border-b border-outline-variant/20 pb-space-sm flex items-center justify-between">
          <div className="flex items-center gap-space-sm">
            <span className="material-symbols-outlined text-primary text-[22px]">schedule</span>
            <h2 className="font-headline-sm text-on-surface">2. Thời lượng & Lịch trình ca thi</h2>
          </div>
          <span className="font-mono text-body-sm text-outline">
            Thời lượng: {exam.durationMinutes} phút
          </span>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-space-md">
          <div className="space-y-2">
            <label className="font-label-md text-on-surface">Chế độ tổ chức thi *</label>
            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => onChange({ deliveryMode: 'PRACTICE' })}
                className={`p-3 rounded-lg border text-left flex flex-col gap-1 transition-all ${
                  exam.deliveryMode !== 'SCHEDULED_MOCK'
                    ? 'border-primary bg-primary/5 text-primary font-bold'
                    : 'border-outline-variant/40 bg-surface-container-low text-on-surface-variant'
                }`}
              >
                <span className="font-label-md">Luyện tập tự do</span>
                <span className="text-[11px] font-normal opacity-80">Học sinh làm bài bất kỳ lúc nào, xem giải thích ngay</span>
              </button>

              <button
                type="button"
                onClick={() => onChange({ deliveryMode: 'SCHEDULED_MOCK' })}
                className={`p-3 rounded-lg border text-left flex flex-col gap-1 transition-all ${
                  exam.deliveryMode === 'SCHEDULED_MOCK'
                    ? 'border-primary bg-primary/5 text-primary font-bold'
                    : 'border-outline-variant/40 bg-surface-container-low text-on-surface-variant'
                }`}
              >
                <span className="font-label-md">Thi thử theo ca</span>
                <span className="text-[11px] font-normal opacity-80">Mở phòng theo khung giờ cố định, đồng bộ nộp bài</span>
              </button>
            </div>
          </div>

          <div className="space-y-1">
            <label className="font-label-md text-on-surface">Thời gian làm bài (phút)</label>
            <input
              type="number"
              value={exam.durationMinutes}
              onChange={(e) => onChange({ durationMinutes: Number(e.target.value) })}
              className="w-full h-10 px-3 text-body-md font-mono bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
            />
          </div>
        </div>

        {exam.deliveryMode === 'SCHEDULED_MOCK' && (
          <div className="p-space-md rounded-lg bg-surface-container-low border border-outline-variant/30 grid grid-cols-1 md:grid-cols-3 gap-space-md animate-fade-in">
            <div className="space-y-1">
              <label className="font-label-sm text-outline">Thời gian mở ca thi (Start)</label>
              <input
                type="datetime-local"
                value={startAt}
                onChange={(e) => {
                  setStartAt(e.target.value);
                  onChange({ startAt: e.target.value });
                }}
                className="w-full h-9 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40"
              />
            </div>
            <div className="space-y-1">
              <label className="font-label-sm text-outline">Thời gian đóng ca thi (End)</label>
              <input
                type="datetime-local"
                value={endAt}
                onChange={(e) => {
                  setEndAt(e.target.value);
                  onChange({ endAt: e.target.value });
                }}
                className="w-full h-9 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40"
              />
            </div>
            <div className="space-y-1">
              <label className="font-label-sm text-outline">Trễ giờ tối đa (Grace period - phút)</label>
              <input
                type="number"
                min={0}
                max={60}
                value={gracePeriod}
                onChange={(e) => {
                  const val = Number(e.target.value);
                  setGracePeriod(val);
                  onChange({ gracePeriodMinutes: val });
                }}
                className="w-full h-9 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40"
              />
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

