import React from 'react';
import type { StudentQuestionContent } from '../../../types/student-cbt';
import { resolveMediaUrl } from '../../../services/api';
import { getQuestionTypeLabel } from '../../../utils/questionLabels';
import { MathView } from '../../../components/MathView';
import { ListeningAudioPlayer } from '../ListeningAudioPlayer';
import type { LocalAnswerState } from '../cbtWorkspaceTypes';
import { CbtAnswerWidget } from './CbtAnswerWidget';

export interface CbtQuestionStageProps {
  totalQuestions: number;
  currentIndex: number;
  currentQuestion: StudentQuestionContent | null;
  currentAnswer: LocalAnswerState;
  loadingQuestion: boolean;
  questionLoadError: string | null;
  answeredCount: number;
  audioKey: string;
  audioPlayCounts: Record<string, number>;
  onExitLobby: () => void;
  onRetryQuestion: () => void;
  onOpenMobilePalette: () => void;
  onIncrementAudioPlay: (key: string, maxPlays?: number) => Promise<string | undefined>;
  onSelectOption: (optId: number) => void;
  onToggleTrueFalse: (itemKey: string, val: boolean) => void;
  onMatchingChange: (nextMatching: Record<string, string>) => void;
  onShortAnswerChange: (text: string) => void;
  onShortAnswerBlur: () => void;
}

export const CbtQuestionStage: React.FC<CbtQuestionStageProps> = ({
  totalQuestions,
  currentIndex,
  currentQuestion,
  currentAnswer,
  loadingQuestion,
  questionLoadError,
  answeredCount,
  audioKey,
  audioPlayCounts,
  onExitLobby,
  onRetryQuestion,
  onOpenMobilePalette,
  onIncrementAudioPlay,
  onSelectOption,
  onToggleTrueFalse,
  onMatchingChange,
  onShortAnswerChange,
  onShortAnswerBlur
}) => {
  if (totalQuestions === 0) {
    return (
      <div className="flex-1 flex flex-col items-center justify-center text-center space-y-3">
        <span className="material-symbols-outlined text-4xl text-rose-500">error</span>
        <p className="text-sm font-semibold text-on-surface">
          Phiên thi chưa có danh sách câu hỏi hợp lệ.
        </p>
        <button
          type="button"
          onClick={onExitLobby}
          className="px-4 py-2 rounded-lg bg-primary text-on-primary text-xs font-bold"
        >
          Quay lại sảnh thi
        </button>
      </div>
    );
  }

  if (questionLoadError && !currentQuestion) {
    return (
      <div className="flex-1 flex flex-col items-center justify-center text-center space-y-3">
        <span className="material-symbols-outlined text-4xl text-rose-500">cloud_off</span>
        <p className="text-sm font-semibold text-rose-700">{questionLoadError}</p>
        <button
          type="button"
          onClick={onRetryQuestion}
          className="px-4 py-2 rounded-lg bg-primary text-on-primary text-xs font-bold"
        >
          Thử tải lại câu hỏi
        </button>
      </div>
    );
  }

  if (loadingQuestion || !currentQuestion) {
    return (
      <div className="flex-1 flex flex-col items-center justify-center text-outline space-y-2">
        <span className="material-symbols-outlined text-4xl animate-spin text-primary">sync</span>
        <p className="text-sm">Đang tải nội dung câu hỏi #{currentIndex + 1}...</p>
      </div>
    );
  }

  const answerWidget = (
    <CbtAnswerWidget
      question={currentQuestion}
      answer={currentAnswer}
      onSelectOption={onSelectOption}
      onToggleTrueFalse={onToggleTrueFalse}
      onMatchingChange={onMatchingChange}
      onShortAnswerChange={onShortAnswerChange}
      onShortAnswerBlur={onShortAnswerBlur}
    />
  );

  return (
    <div className="space-y-5 max-w-5xl mx-auto w-full">
      {/* Question Header & Mobile Palette Button */}
      <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-outline-variant/30">
        <div className="flex items-center gap-2 flex-wrap">
          <span className="px-3 py-1 rounded-lg bg-primary text-on-primary font-bold text-xs sm:text-sm shadow-sm">
            Câu {currentIndex + 1} / {totalQuestions}
          </span>
          <span className="text-xs font-mono px-2 py-0.5 rounded bg-surface-container-high text-outline">
            {currentQuestion.questionCode}
          </span>
          <span className="text-xs font-semibold px-2 py-0.5 rounded bg-primary-container text-on-primary">
            {getQuestionTypeLabel(currentQuestion.questionType)}
          </span>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onOpenMobilePalette}
            className="lg:hidden px-3 py-1.5 rounded-lg bg-primary/10 text-primary border border-primary/30 text-xs font-bold flex items-center gap-1.5"
          >
            <span className="material-symbols-outlined text-[16px]">apps</span>
            <span>
              Bảng câu hỏi ({answeredCount}/{totalQuestions})
            </span>
          </button>

          <div className="hidden lg:flex items-center gap-2 text-[11px] text-outline">
            <span>Phím tắt:</span>
            <kbd className="px-1.5 py-0.5 rounded bg-surface-container-high border text-on-surface">
              ←
            </kbd>
            <kbd className="px-1.5 py-0.5 rounded bg-surface-container-high border text-on-surface">
              →
            </kbd>
            <span>Chuyển câu</span>
            {currentQuestion.questionType === 'SINGLE_CHOICE' && (
              <>
                <kbd className="px-1.5 py-0.5 rounded bg-surface-container-high border text-on-surface">
                  1..4
                </kbd>
                <span>Chọn A-D</span>
              </>
            )}
            <kbd className="px-1.5 py-0.5 rounded bg-surface-container-high border text-on-surface">
              F
            </kbd>
            <span>Cờ</span>
          </div>
        </div>
      </div>

      {/* Split-pane Reading Layout vs Standard Single Column */}
      {currentQuestion.questionGroup ? (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
          <div className="lg:col-span-6 p-4 sm:p-5 rounded-2xl bg-surface-container-lowest border border-outline-variant/40 space-y-4 max-h-[62vh] overflow-y-auto">
            <div className="flex items-center gap-2 text-primary font-bold text-xs uppercase tracking-wide">
              <span className="material-symbols-outlined text-[18px]">menu_book</span>
              <span>{currentQuestion.questionGroup.title || 'Ngữ liệu chung'}</span>
            </div>

            {(currentQuestion.audioUrl ||
              currentQuestion.questionGroup.audioUrl ||
              currentQuestion.questionGroup.audioProtected) && (
              <ListeningAudioPlayer
                key={audioKey}
                audioKey={audioKey}
                audioUrl={currentQuestion.audioUrl || currentQuestion.questionGroup.audioUrl || ''}
                audioProtected={Boolean(currentQuestion.questionGroup.audioProtected)}
                durationSec={
                  currentQuestion.audioDurationSec ||
                  currentQuestion.questionGroup.audioDurationSec
                }
                maxPlays={currentQuestion.maxPlays || currentQuestion.questionGroup.maxPlays}
                playCount={audioPlayCounts[audioKey] || 0}
                onIncrementPlay={() =>
                  onIncrementAudioPlay(
                    audioKey,
                    currentQuestion.maxPlays || currentQuestion.questionGroup?.maxPlays || 2
                  )
                }
              />
            )}

            <div className="text-sm leading-relaxed text-on-surface">
              <MathView content={currentQuestion.questionGroup.passageText || ''} />
            </div>

            {currentQuestion.questionGroup.imageUrl && (
              <img
                src={
                  resolveMediaUrl(currentQuestion.questionGroup.imageUrl) ||
                  currentQuestion.questionGroup.imageUrl
                }
                alt="Hình minh họa ngữ liệu"
                className="max-h-64 max-w-full rounded-xl border border-outline-variant/30 object-contain bg-white"
              />
            )}
          </div>

          <div className="lg:col-span-6 p-4 sm:p-5 rounded-2xl bg-surface-container-lowest border border-outline-variant/40 space-y-5">
            <div className="text-sm sm:text-base font-medium text-on-surface leading-relaxed">
              <MathView content={currentQuestion.content} />
            </div>
            {currentQuestion.imageUrl && (
              <img
                src={resolveMediaUrl(currentQuestion.imageUrl) || currentQuestion.imageUrl}
                alt="Hình minh họa câu hỏi"
                className="max-h-72 max-w-full rounded-xl border border-outline-variant/30 object-contain bg-white"
              />
            )}
            {answerWidget}
          </div>
        </div>
      ) : (
        <div className="p-4 sm:p-6 rounded-2xl bg-surface-container-lowest border border-outline-variant/40 space-y-5">
          {currentQuestion.audioUrl && (
            <ListeningAudioPlayer
              key={audioKey}
              audioKey={audioKey}
              audioUrl={currentQuestion.audioUrl}
              durationSec={currentQuestion.audioDurationSec}
              maxPlays={currentQuestion.maxPlays}
              playCount={audioPlayCounts[audioKey] || 0}
              onIncrementPlay={() =>
                onIncrementAudioPlay(audioKey, currentQuestion.maxPlays || 2)
              }
            />
          )}

          <div className="text-sm sm:text-base md:text-lg font-medium text-on-surface leading-relaxed">
            <MathView content={currentQuestion.content} />
          </div>

          {currentQuestion.imageUrl && (
            <img
              src={resolveMediaUrl(currentQuestion.imageUrl) || currentQuestion.imageUrl}
              alt="Hình minh họa câu hỏi"
              className="max-h-80 max-w-full rounded-xl border border-outline-variant/30 object-contain bg-white"
            />
          )}

          {answerWidget}
        </div>
      )}
    </div>
  );
};
