import React from 'react';
import type { PublicExamSummary } from '../../../types/student-cbt';
import { formatDifficultyVi } from '../../../types/exam';
import { formatVnd } from '../../../utils/cbt';

export interface PublicExamCardProps {
  exam: PublicExamSummary;
  startingId: number | null;
  onStartExam: (exam: PublicExamSummary) => void;
  onUnlockExam: (exam: PublicExamSummary) => void;
  onViewPricing: () => void;
}

export const PublicExamCard: React.FC<PublicExamCardProps> = ({
  exam,
  startingId,
  onStartExam,
  onUnlockExam,
  onViewPricing
}) => {
  const isFree = !exam.pricingType || exam.pricingType === 'FREE';
  const isLocked = !isFree && exam.hasAccess === false;
  const isPackageOnly = exam.pricingType === 'PACKAGE' && (!exam.price || exam.price <= 0);

  return (
    <div className="p-5 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 hover:border-primary/50 hover:shadow-md transition-all flex flex-col justify-between space-y-4">
      <div className="space-y-2.5">
        <div className="flex items-center justify-between gap-2 flex-wrap">
          <span className="text-[11px] font-bold px-2.5 py-0.5 rounded-full bg-primary-container text-on-primary">
            {exam.subjectName}
          </span>

          <div className="flex items-center gap-1.5">
            {isFree ? (
              <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800">
                Miễn phí
              </span>
            ) : exam.hasAccess ? (
              <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800 flex items-center gap-0.5">
                <span className="material-symbols-outlined text-[12px]">lock_open</span>
                Đã mở khóa
              </span>
            ) : (
              <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-amber-100 text-amber-900 flex items-center gap-0.5">
                <span className="material-symbols-outlined text-[12px]">lock</span>
                {isPackageOnly ? 'Theo gói VIP' : formatVnd(exam.price)}
              </span>
            )}
            <span className="text-[11px] font-mono text-outline">{exam.examCode}</span>
          </div>
        </div>

        <h3 className="font-headline-sm font-bold text-base text-on-surface line-clamp-2">
          {exam.title}
        </h3>

        <p className="text-xs text-on-surface-variant line-clamp-2">
          {exam.description ||
            'Đề thi khảo sát năng lực V-SAT bám sát cấu trúc 4 phần với câu hỏi thực tế và bài toán liên môn.'}
        </p>

        {/* Badges metadata */}
        <div className="grid grid-cols-3 gap-2 pt-1 border-t border-outline-variant/20 text-center tabular-nums">
          <div className="p-1.5 rounded bg-surface-container-low">
            <div className="text-[10px] text-outline">Thời gian</div>
            <div className="font-bold text-xs text-on-surface">{exam.durationMinutes} phút</div>
          </div>
          <div className="p-1.5 rounded bg-surface-container-low">
            <div className="text-[10px] text-outline">Số câu</div>
            <div className="font-bold text-xs text-on-surface">{exam.questionCount} câu</div>
          </div>
          <div className="p-1.5 rounded bg-surface-container-low">
            <div className="text-[10px] text-outline">Độ khó</div>
            <div className="font-bold text-xs text-amber-700">
              {formatDifficultyVi(exam.difficulty)}
            </div>
          </div>
        </div>
      </div>

      {isLocked ? (
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => onUnlockExam(exam)}
            className="flex-1 py-2.5 px-4 rounded-xl bg-amber-600 hover:bg-amber-700 text-white font-label-md text-xs font-bold transition-all flex items-center justify-center gap-1.5 shadow-sm"
          >
            <span className="material-symbols-outlined text-[18px]">qr_code_2</span>
            <span>
              {isPackageOnly ? 'Xem gói mở khóa' : `Mở khóa ngay (${formatVnd(exam.price)})`}
            </span>
          </button>
          <button
            type="button"
            onClick={onViewPricing}
            className="px-3 py-2.5 rounded-xl border border-outline-variant/50 text-on-surface-variant hover:bg-surface-container text-xs font-bold"
            title="Xem các gói ôn thi ưu đãi"
          >
            Gói VIP
          </button>
        </div>
      ) : (
        <button
          type="button"
          onClick={() => onStartExam(exam)}
          disabled={startingId !== null}
          className="w-full py-2.5 px-4 rounded-xl bg-primary text-on-primary font-label-md text-sm font-bold hover:bg-primary/90 transition-all flex items-center justify-center gap-2 shadow-sm disabled:opacity-50"
        >
          {startingId === exam.id ? (
            <>
              <span className="material-symbols-outlined text-[18px] animate-spin">sync</span>
              <span>Đang chuẩn bị đề thi...</span>
            </>
          ) : (
            <>
              <span className="material-symbols-outlined text-[18px]">play_circle</span>
              <span>Bắt đầu làm bài (CBT)</span>
            </>
          )}
        </button>
      )}
    </div>
  );
};
