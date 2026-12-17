import React from 'react';
import { formatCountdown } from '../../../utils/cbt';

export interface CbtWorkspaceHeaderProps {
  sessionId: number;
  variantCode?: string | null;
  examTitle: string;
  isProctoring: boolean;
  isFullscreen: boolean;
  violationCount: number;
  remainingSeconds: number;
  isSaving: boolean;
  syncError: string | null;
  dirtyCount: number;
  lastSavedTime: string | null;
  submitError: string | null;
  isBookmarked: boolean;
  onExitLobby: () => void;
  onRequestFullscreen: () => void;
  onSyncDirty: () => void;
  onRetrySubmit: () => void;
  onToggleBookmark: () => void;
  onOpenSubmitModal: () => void;
}

export const CbtWorkspaceHeader: React.FC<CbtWorkspaceHeaderProps> = ({
  sessionId,
  variantCode,
  examTitle,
  isProctoring,
  isFullscreen,
  violationCount,
  remainingSeconds,
  isSaving,
  syncError,
  dirtyCount,
  lastSavedTime,
  submitError,
  isBookmarked,
  onExitLobby,
  onRequestFullscreen,
  onSyncDirty,
  onRetrySubmit,
  onToggleBookmark,
  onOpenSubmitModal
}) => {
  return (
    <>
      {/* Proctoring Non-fullscreen Banner Alert */}
      {isProctoring && !isFullscreen && (
        <div className="bg-rose-600 text-white px-4 sm:px-6 py-2 text-xs font-semibold flex flex-wrap items-center justify-between gap-2 flex-shrink-0 shadow-sm z-30">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
              fullscreen_exit
            </span>
            <span>
              Chế độ Giám sát nghiêm ngặt (Proctoring): Bạn phải duy trì toàn màn hình trong suốt
              thời gian làm bài.
            </span>
          </div>
          <button
            type="button"
            onClick={onRequestFullscreen}
            className="px-3 py-1 rounded-lg bg-white text-rose-700 font-bold hover:bg-rose-50 transition-colors text-xs flex items-center gap-1 shadow-sm"
          >
            <span className="material-symbols-outlined text-[16px]">fullscreen</span>
            <span>Bật toàn màn hình</span>
          </button>
        </div>
      )}

      {/* Unsynced Local Save Warning Banner */}
      {(syncError || dirtyCount > 0) && !isSaving && syncError && (
        <div className="bg-amber-50 border-b border-amber-300 text-amber-900 px-4 sm:px-6 py-2 text-xs font-semibold flex flex-wrap items-center justify-between gap-2 flex-shrink-0 z-30">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-[18px] text-amber-700">cloud_off</span>
            <span>
              Chưa đồng bộ máy chủ — Đang lưu cục bộ ({dirtyCount} câu chờ đồng bộ). {syncError}
            </span>
          </div>
          <button
            type="button"
            onClick={onSyncDirty}
            className="px-3 py-1 rounded-lg bg-amber-600 hover:bg-amber-700 text-white font-bold text-xs flex items-center gap-1"
          >
            <span className="material-symbols-outlined text-[15px]">sync</span>
            <span>Thử đồng bộ</span>
          </button>
        </div>
      )}

      {/* Submit Error Banner */}
      {submitError && (
        <div className="bg-rose-50 border-b border-rose-200 text-rose-800 px-4 sm:px-6 py-2 text-xs font-semibold flex items-center justify-between gap-2 flex-shrink-0 z-30">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-[18px] text-rose-600">error</span>
            <span>{submitError}</span>
          </div>
          <button
            type="button"
            onClick={onRetrySubmit}
            className="px-3 py-1 rounded-lg bg-rose-600 text-white font-bold hover:bg-rose-700 flex-shrink-0"
          >
            Thử nộp lại
          </button>
        </div>
      )}

      {/* Top Exam Header Bar */}
      <div className="min-h-[56px] px-3 sm:px-6 py-2 bg-surface-container-lowest border-b border-outline-variant/30 flex items-center justify-between gap-2 flex-shrink-0 z-20">
        <div className="flex items-center gap-2 sm:gap-3 min-w-0">
          <button
            type="button"
            onClick={onExitLobby}
            className="p-1.5 rounded-lg text-outline hover:text-on-surface hover:bg-surface-container-high transition-colors flex-shrink-0"
            title="Thoát về sảnh thi"
          >
            <span className="material-symbols-outlined text-[20px]">arrow_back</span>
          </button>
          <div className="flex flex-col min-w-0">
            <h1 className="font-headline-sm text-xs sm:text-sm font-bold text-on-surface truncate">
              {examTitle}
            </h1>
            <div className="flex items-center gap-1.5 text-[10px] sm:text-[11px] text-outline flex-wrap">
              <span>Phiên #{sessionId}</span>
              {variantCode && (
                <>
                  <span>•</span>
                  <span className="font-mono font-bold text-primary">Mã đề {variantCode}</span>
                </>
              )}
              <span className="hidden sm:inline">•</span>
              <span className="hidden sm:inline font-medium text-emerald-700">Chế độ thi CBT</span>
              {isProctoring && (
                <span
                  className={`font-bold px-1.5 py-0.5 rounded-full flex items-center gap-1 ${
                    violationCount > 0 ? 'bg-rose-100 text-rose-800' : 'bg-primary/10 text-primary'
                  }`}
                >
                  <span className="material-symbols-outlined text-[13px]">security</span>
                  <span>{violationCount}/3</span>
                </span>
              )}
            </div>
          </div>
        </div>

        {/* Center: Timer & Auto-save Status */}
        <div className="flex items-center gap-2 sm:gap-4 flex-shrink-0">
          <div
            className={`flex items-center gap-1.5 px-2.5 sm:px-3 py-1 rounded-xl border font-mono tabular-nums text-xs sm:text-sm font-bold shadow-sm ${
              remainingSeconds <= 300
                ? 'bg-rose-50 text-rose-700 border-rose-500 ring-1 ring-rose-300'
                : 'bg-surface-container-high text-primary border-outline-variant/40'
            }`}
          >
            <span className="material-symbols-outlined text-[16px] sm:text-[18px]">alarm</span>
            <span>{formatCountdown(remainingSeconds)}</span>
          </div>

          <div className="hidden xl:flex items-center gap-1.5 text-xs text-on-surface-variant font-medium">
            {isSaving ? (
              <>
                <span className="material-symbols-outlined text-[15px] animate-spin text-primary">
                  sync
                </span>
                <span>Đang lưu...</span>
              </>
            ) : syncError ? (
              <span className="text-amber-700 font-semibold flex items-center gap-1">
                <span className="material-symbols-outlined text-[15px]">cloud_off</span>
                <span>Chưa đồng bộ máy chủ — Đang lưu cục bộ</span>
              </span>
            ) : lastSavedTime ? (
              <>
                <span className="material-symbols-outlined text-[15px] text-emerald-600">
                  cloud_done
                </span>
                <span>Đã lưu lúc {lastSavedTime}</span>
              </>
            ) : (
              <span>Tự động lưu mỗi 15s</span>
            )}
          </div>
        </div>

        {/* Right: Controls */}
        <div className="flex items-center gap-1.5 sm:gap-2.5 flex-shrink-0">
          {isProctoring && (
            <button
              type="button"
              onClick={onRequestFullscreen}
              className={`hidden sm:flex p-1.5 rounded-lg border transition-colors items-center gap-1 text-xs font-semibold ${
                isFullscreen
                  ? 'bg-surface text-outline border-outline-variant/30 hover:bg-surface-container-high'
                  : 'bg-rose-50 text-rose-700 border-rose-400'
              }`}
              title={isFullscreen ? 'Đang toàn màn hình' : 'Nhấn để vào toàn màn hình'}
            >
              <span className="material-symbols-outlined text-[18px]">
                {isFullscreen ? 'fullscreen_exit' : 'fullscreen'}
              </span>
            </button>
          )}

          <button
            type="button"
            onClick={onToggleBookmark}
            className={`flex items-center gap-1 px-2 sm:px-3 py-1.5 rounded-lg text-xs font-semibold border transition-colors ${
              isBookmarked
                ? 'bg-amber-100 text-amber-900 border-amber-300'
                : 'bg-surface text-outline border-outline-variant/40 hover:bg-surface-container-high'
            }`}
            title="Đánh dấu câu hỏi (F)"
          >
            <span className="material-symbols-outlined text-[16px]">
              {isBookmarked ? 'bookmark' : 'bookmark_border'}
            </span>
            <span className="hidden md:inline">Đánh dấu (F)</span>
          </button>

          <button
            type="button"
            onClick={onOpenSubmitModal}
            className="px-3 sm:px-4 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white font-label-md text-xs font-bold transition-all shadow-sm flex items-center gap-1"
          >
            <span className="material-symbols-outlined text-[16px]">send</span>
            <span>Nộp bài</span>
          </button>
        </div>
      </div>
    </>
  );
};
