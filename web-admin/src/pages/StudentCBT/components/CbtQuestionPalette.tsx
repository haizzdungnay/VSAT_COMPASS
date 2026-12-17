import React from 'react';
import { isLocalAnswerPresent, type LocalAnswerState } from '../cbtWorkspaceTypes';

export interface CbtQuestionPaletteProps {
  questionIds: number[];
  currentIndex: number;
  answers: Record<number, LocalAnswerState>;
  answeredCount: number;
  bookmarkedCount: number;
  isSubmitting: boolean;
  mobileOpen: boolean;
  onCloseMobile: () => void;
  onSelectQuestion: (index: number) => void;
  onRequestSubmit: () => void;
}

const PaletteBody: React.FC<
  Pick<
    CbtQuestionPaletteProps,
    | 'questionIds'
    | 'currentIndex'
    | 'answers'
    | 'answeredCount'
    | 'bookmarkedCount'
    | 'isSubmitting'
    | 'onSelectQuestion'
    | 'onRequestSubmit'
  >
> = ({
  questionIds,
  currentIndex,
  answers,
  answeredCount,
  bookmarkedCount,
  isSubmitting,
  onSelectQuestion,
  onRequestSubmit
}) => (
  <>
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h3 className="font-headline-sm font-bold text-sm text-on-surface">
          Bảng câu hỏi ({questionIds.length})
        </h3>
        <span className="text-xs font-semibold text-primary">
          Đã làm: {answeredCount}/{questionIds.length}
        </span>
      </div>

      {/* Status Legend */}
      <div className="grid grid-cols-2 gap-2 text-[11px] text-on-surface-variant pt-1 border-t border-outline-variant/20">
        <div className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded bg-primary" />
          <span>Đã trả lời</span>
        </div>
        <div className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded bg-surface-container-high border" />
          <span>Chưa làm</span>
        </div>
        <div className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded border-2 border-primary bg-primary/20" />
          <span>Đang xem</span>
        </div>
        <div className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded bg-amber-400" />
          <span>Đánh dấu cờ</span>
        </div>
      </div>

      {/* Questions Grid */}
      <div className="grid grid-cols-5 gap-2 max-h-[50vh] overflow-y-auto p-1">
        {questionIds.map((qId, idx) => {
          const isCurrent = idx === currentIndex;
          const answered = isLocalAnswerPresent(answers[qId]);
          const bookmarked = answers[qId]?.bookmarked;

          return (
            <button
              key={qId}
              type="button"
              onClick={() => onSelectQuestion(idx)}
              className={`relative h-10 rounded-xl font-bold text-xs transition-all flex items-center justify-center ${
                isCurrent
                  ? 'ring-2 ring-primary ring-offset-2 border-primary font-black bg-primary/15 text-primary'
                  : answered
                    ? 'bg-primary text-on-primary shadow-sm'
                    : 'bg-surface-container-high text-on-surface-variant hover:bg-surface-container-highest'
              }`}
            >
              <span>{idx + 1}</span>
              {bookmarked && (
                <span className="absolute -top-1 -right-1 w-2.5 h-2.5 rounded-full bg-amber-500 ring-2 ring-white" />
              )}
            </button>
          );
        })}
      </div>
    </div>

    {/* Bottom Palette Actions */}
    <div className="space-y-3 pt-4 border-t border-outline-variant/30">
      <div className="text-xs text-on-surface-variant space-y-1">
        <div className="flex justify-between">
          <span>Số câu hoàn thành:</span>
          <span className="font-bold text-emerald-700">{answeredCount}</span>
        </div>
        <div className="flex justify-between">
          <span>Số câu đánh dấu:</span>
          <span className="font-bold text-amber-700">{bookmarkedCount}</span>
        </div>
        <div className="flex justify-between">
          <span>Số câu còn lại:</span>
          <span className="font-bold text-outline">{questionIds.length - answeredCount}</span>
        </div>
      </div>

      <button
        type="button"
        onClick={onRequestSubmit}
        disabled={isSubmitting}
        className="w-full py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-label-md text-sm font-bold transition-all shadow-sm flex items-center justify-center gap-1.5 disabled:opacity-50"
      >
        <span className="material-symbols-outlined text-[18px]">verified</span>
        <span>Nộp bài thi</span>
      </button>
    </div>
  </>
);

export const CbtQuestionPalette: React.FC<CbtQuestionPaletteProps> = ({
  questionIds,
  currentIndex,
  answers,
  answeredCount,
  bookmarkedCount,
  isSubmitting,
  mobileOpen,
  onCloseMobile,
  onSelectQuestion,
  onRequestSubmit
}) => {
  const handleSubmitFromPalette = () => {
    onCloseMobile();
    onRequestSubmit();
  };

  return (
    <>
      {/* Desktop Right Sidebar */}
      <aside className="hidden lg:flex w-72 bg-surface-container-lowest border-l border-outline-variant/30 p-4 flex-col justify-between flex-shrink-0">
        <PaletteBody
          questionIds={questionIds}
          currentIndex={currentIndex}
          answers={answers}
          answeredCount={answeredCount}
          bookmarkedCount={bookmarkedCount}
          isSubmitting={isSubmitting}
          onSelectQuestion={onSelectQuestion}
          onRequestSubmit={handleSubmitFromPalette}
        />
      </aside>

      {/* Mobile / Tablet Slide-over Question Palette Drawer */}
      {mobileOpen && (
        <div
          className="fixed inset-0 z-50 lg:hidden bg-black/50 flex justify-end"
          onClick={(e) => {
            if (e.target === e.currentTarget) onCloseMobile();
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-label="Bảng điều hướng câu hỏi"
            className="w-[86vw] max-w-xs h-full bg-surface-container-lowest p-4 flex flex-col justify-between shadow-2xl border-l border-outline-variant/30 overflow-y-auto"
          >
            <div className="space-y-4">
              <div className="flex items-center justify-between pb-2 border-b border-outline-variant/20">
                <span className="font-bold text-sm text-primary">Điều hướng câu hỏi</span>
                <button
                  type="button"
                  onClick={onCloseMobile}
                  className="p-1.5 rounded-lg text-outline hover:bg-surface-container"
                  aria-label="Đóng bảng câu hỏi"
                >
                  <span className="material-symbols-outlined text-[20px]">close</span>
                </button>
              </div>
              <PaletteBody
                questionIds={questionIds}
                currentIndex={currentIndex}
                answers={answers}
                answeredCount={answeredCount}
                bookmarkedCount={bookmarkedCount}
                isSubmitting={isSubmitting}
                onSelectQuestion={onSelectQuestion}
                onRequestSubmit={handleSubmitFromPalette}
              />
            </div>
          </div>
        </div>
      )}
    </>
  );
};
