import React from 'react';
import type { StudentSessionInfo } from '../../../types/student-cbt';
import { formatResultPolicyVi } from '../../../utils/cbt';
import { formatDateTime, formatSpentTime } from '../../../utils/formatters';

export interface ScorecardSummaryBannerProps {
  session: StudentSessionInfo;
  examTitle: string;
  totalQuestionCount: number;
  isScoreReleased: boolean;
  loadError: string | null;
  refreshingResult: boolean;
  refreshError: string | null;
  onRefreshResult: () => void;
  onReturnToLobby: () => void;
}

export const ScorecardSummaryBanner: React.FC<ScorecardSummaryBannerProps> = ({
  session,
  examTitle,
  totalQuestionCount,
  isScoreReleased,
  loadError,
  refreshingResult,
  refreshError,
  onRefreshResult,
  onReturnToLobby
}) => {
  const scoreDisplay =
    session.score !== undefined && session.score !== null ? Number(session.score).toFixed(2) : '--';
  const rawScoreDisplay =
    session.rawScore !== undefined && session.rawScore !== null
      ? Number(session.rawScore).toFixed(1)
      : '--';
  const maxRawScoreDisplay =
    session.maxRawScore !== undefined && session.maxRawScore !== null
      ? Number(session.maxRawScore).toFixed(1)
      : '150.0';
  const percentDisplay =
    session.scorePercentage !== undefined && session.scorePercentage !== null
      ? Number(session.scorePercentage).toFixed(1)
      : '--';
  const correctCount = session.correctCount ?? 0;

  return (
    <div className="p-6 md:p-8 rounded-3xl bg-surface-container-lowest border border-outline-variant/30 shadow-md space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-outline-variant/20 pb-4">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-[11px] font-bold tracking-wider uppercase px-2.5 py-0.5 rounded-full bg-emerald-100 text-emerald-800">
              Hoàn thành bài thi
            </span>
            {session.variantCode && (
              <span className="text-[11px] font-mono font-bold px-2.5 py-0.5 rounded-full bg-primary/10 text-primary">
                Mã đề {session.variantCode}
              </span>
            )}
          </div>
          <h1 className="font-headline-lg font-bold text-xl md:text-2xl text-on-surface mt-1">
            Bảng Điểm Kết Quả: {examTitle}
          </h1>
          <p className="text-xs text-outline mt-0.5">
            Mã phiên thi: #{session.id} • Thời gian nộp bài:{' '}
            {session.submittedAt
              ? formatDateTime(session.submittedAt, { includeSeconds: true, fallback: 'Vừa xong' })
              : 'Vừa xong'}
          </p>
        </div>

        <button
          type="button"
          onClick={onReturnToLobby}
          className="self-start sm:self-center px-4 py-2 rounded-xl bg-surface-container-high hover:bg-surface-container-highest text-on-surface font-semibold text-xs flex items-center gap-1.5 transition-colors"
        >
          <span className="material-symbols-outlined text-[18px]">arrow_back</span>
          <span>Về sảnh thi</span>
        </button>
      </div>

      {loadError && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-xs font-semibold flex items-center gap-2">
          <span className="material-symbols-outlined text-[18px] text-rose-600">error</span>
          <span>{loadError}</span>
        </div>
      )}

      {!isScoreReleased ? (
        <div className="p-6 rounded-2xl bg-amber-50 border border-amber-200 space-y-4">
          <div className="flex items-start gap-3">
            <span className="material-symbols-outlined text-amber-700 text-[28px]">lock_clock</span>
            <div className="space-y-1">
              <h2 className="font-headline-sm font-bold text-base text-amber-950">
                Bài thi đã nộp — Điểm &amp; đáp án đang tạm khóa theo chính sách ca thi
              </h2>
              <p className="text-xs text-amber-900">
                Chính sách áp dụng:{' '}
                <span className="font-semibold">{formatResultPolicyVi(session.resultPolicy)}</span>.
                {session.resultAvailableAt
                  ? ` Dự kiến công bố sau: ${formatDateTime(session.resultAvailableAt)}.`
                  : ' Kết quả sẽ hiển thị sau khi ca thi kết thúc hoặc quản trị viên công bố.'}
              </p>
              {refreshError && <p className="text-xs text-rose-700 font-semibold">{refreshError}</p>}
            </div>
          </div>
          <div>
            <button
              type="button"
              onClick={onRefreshResult}
              disabled={refreshingResult}
              className="px-4 py-2 rounded-xl bg-amber-700 hover:bg-amber-800 text-white text-xs font-bold flex items-center gap-1.5 disabled:opacity-50 transition-colors"
            >
              <span
                className={`material-symbols-outlined text-[16px] ${refreshingResult ? 'animate-spin' : ''}`}
              >
                refresh
              </span>
              <span>{refreshingResult ? 'Đang kiểm tra...' : 'Kiểm tra lại kết quả'}</span>
            </button>
          </div>
        </div>
      ) : (
        /* 4 Score Metrics */
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-4 tabular-nums">
          <div className="p-4 rounded-2xl bg-primary-fixed/60 border border-primary/25 space-y-1">
            <span className="text-xs text-outline font-semibold">Điểm quy chuẩn V-SAT</span>
            <div className="flex items-baseline gap-1">
              <span className="font-headline-lg text-3xl font-black text-primary">
                {scoreDisplay}
              </span>
              <span className="text-xs text-outline">/ 10</span>
            </div>
            <p className="text-[11px] text-on-surface-variant">Thang điểm chuẩn hóa tuyển sinh</p>
          </div>

          <div className="p-4 rounded-2xl bg-surface-container-low border border-outline-variant/30 space-y-1">
            <span className="text-xs text-outline font-semibold">Điểm thô đạt được</span>
            <div className="flex items-baseline gap-1">
              <span className="font-headline-lg text-2xl font-bold text-on-surface">
                {rawScoreDisplay}
              </span>
              <span className="text-xs text-outline">/ {maxRawScoreDisplay}</span>
            </div>
            <p className="text-[11px] text-on-surface-variant">Tổng điểm các câu hỏi đã làm</p>
          </div>

          <div className="p-4 rounded-2xl bg-surface-container-low border border-outline-variant/30 space-y-1">
            <span className="text-xs text-outline font-semibold">Tỷ lệ chính xác</span>
            <div className="flex items-baseline gap-1">
              <span className="font-headline-lg text-2xl font-bold text-emerald-700">
                {percentDisplay}%
              </span>
              <span className="text-xs text-outline">
                ({correctCount}/{totalQuestionCount})
              </span>
            </div>
            <p className="text-[11px] text-on-surface-variant">Số lượng câu trả lời đúng</p>
          </div>

          <div className="p-4 rounded-2xl bg-surface-container-low border border-outline-variant/30 space-y-1">
            <span className="text-xs text-outline font-semibold">Thời gian làm bài</span>
            <div className="font-headline-lg text-xl font-bold text-on-surface">
              {formatSpentTime(session.timeSpentSeconds)}
            </div>
            <p className="text-[11px] text-on-surface-variant">Tốc độ làm bài thực tế</p>
          </div>
        </div>
      )}
    </div>
  );
};
