import React, { useCallback, useEffect, useMemo, useState } from 'react';
import type { StudentQuestionContent, StudentSessionInfo } from '../../types/student-cbt';
import { fetchSessionQuestion, submitStudentSession } from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';
import { isLocalAnswerPresent } from './cbtWorkspaceTypes';
import { useCbtTimer } from './hooks/useCbtTimer';
import { useCbtProctoring } from './hooks/useCbtProctoring';
import { useCbtSessionSync } from './hooks/useCbtSessionSync';
import { useCbtKeyboardShortcuts } from './hooks/useCbtKeyboardShortcuts';
import { CbtWorkspaceHeader } from './components/CbtWorkspaceHeader';
import { CbtQuestionStage } from './components/CbtQuestionStage';
import { CbtQuestionPalette } from './components/CbtQuestionPalette';
import { CbtProctoringWarningModal, CbtSubmitModal } from './components/CbtModals';

interface StudentCBTWorkspaceProps {
  session: StudentSessionInfo;
  examTitle: string;
  durationMinutes: number;
  onFinishSession: (submittedSession: StudentSessionInfo) => void;
  onExitLobby: () => void;
}

export const StudentCBTWorkspace: React.FC<StudentCBTWorkspaceProps> = ({
  session,
  examTitle,
  durationMinutes,
  onFinishSession,
  onExitLobby
}) => {
  const questionIds = useMemo(
    () =>
      session.orderedQuestionIds && session.orderedQuestionIds.length > 0
        ? session.orderedQuestionIds
        : [],
    [session.orderedQuestionIds]
  );

  const [currentIndex, setCurrentIndex] = useState<number>(0);
  const [questionCache, setQuestionCache] = useState<Record<number, StudentQuestionContent>>({});
  const [questionLoadError, setQuestionLoadError] = useState<string | null>(null);
  const [retryToken, setRetryToken] = useState<number>(0);
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [showSubmitModal, setShowSubmitModal] = useState<boolean>(false);
  const [mobilePaletteOpen, setMobilePaletteOpen] = useState<boolean>(false);

  const currentQId = questionIds[currentIndex];
  const currentQuestion = questionCache[currentQId] || null;
  const loadingQuestion = !questionCache[currentQId];
  const isProctoring = Boolean(session.proctoringEnabled) || session.mode === 'SCHEDULED_MOCK';

  const {
    answers,
    audioPlayCounts,
    lastSavedTime,
    syncError,
    isSaving,
    dirtyCount,
    flushElapsedForQuestion,
    resetQuestionEnteredAt,
    persistIfDirty,
    syncAllDirtyAnswers,
    handleIncrementAudioPlay,
    handleSelectOption,
    handleToggleTrueFalse,
    handleShortAnswerChange,
    handleMatchingChange,
    handleToggleBookmark
  } = useCbtSessionSync(session.id, currentQId);

  const currentAnswer = answers[currentQId] || { bookmarked: false, isDirty: false };
  const audioKey = currentQuestion?.questionGroup?.id
    ? `g:${currentQuestion.questionGroup.id}`
    : currentQuestion
      ? `q:${currentQuestion.id}`
      : '';

  const handleSubmitExam = useCallback(async () => {
    if (isSubmitting) return;
    setIsSubmitting(true);
    setSubmitError(null);
    try {
      await syncAllDirtyAnswers();
      const submitted = await submitStudentSession(session.id);
      onFinishSession(submitted);
    } catch (err: unknown) {
      setSubmitError(
        getErrorMessage(
          err,
          'Không thể nộp bài lên máy chủ. Vui lòng kiểm tra kết nối và thử lại.'
        )
      );
    } finally {
      setIsSubmitting(false);
    }
  }, [isSubmitting, syncAllDirtyAnswers, session.id, onFinishSession]);

  const remainingSeconds = useCbtTimer(
    session,
    durationMinutes,
    () => {
      void handleSubmitExam();
    },
    isSubmitting
  );

  const {
    violationCount,
    warningModal,
    isFullscreen,
    handleRequestFullscreen,
    dismissWarningAndReenter
  } = useCbtProctoring({
    sessionId: session.id,
    isProctoring,
    onAutoSubmit: () => {
      void handleSubmitExam();
    }
  });

  useEffect(() => {
    if (!currentQId || questionCache[currentQId]) return;

    let isMounted = true;
    fetchSessionQuestion(session.id, currentQId)
      .then((q) => {
        if (!isMounted) return;
        if (q) {
          setQuestionLoadError(null);
          setQuestionCache((prev) => ({ ...prev, [currentQId]: q }));
        } else {
          setQuestionLoadError(`Không tìm thấy nội dung câu hỏi #${currentQId}.`);
        }
      })
      .catch((err: unknown) => {
        if (!isMounted) return;
        setQuestionLoadError(getErrorMessage(err, 'Không thể tải câu hỏi từ máy chủ.'));
      });

    return () => {
      isMounted = false;
    };
  }, [currentQId, session.id, questionCache, retryToken]);

  const goToQuestion = useCallback(
    (index: number) => {
      if (index < 0 || index >= questionIds.length) return;
      if (currentQId) {
        flushElapsedForQuestion(currentQId);
        persistIfDirty(currentQId);
      }
      resetQuestionEnteredAt();
      setCurrentIndex(index);
      setMobilePaletteOpen(false);
    },
    [questionIds.length, currentQId, flushElapsedForQuestion, persistIfDirty, resetQuestionEnteredAt]
  );

  useCbtKeyboardShortcuts({
    currentIndex,
    currentQuestion,
    showSubmitModal,
    isSubmitting,
    mobilePaletteOpen,
    onCloseSubmitModal: () => setShowSubmitModal(false),
    onCloseMobilePalette: () => setMobilePaletteOpen(false),
    onGoToQuestion: goToQuestion,
    onToggleBookmark: handleToggleBookmark,
    onSelectOption: handleSelectOption
  });

  const answeredCount = questionIds.filter((id) => isLocalAnswerPresent(answers[id])).length;
  const bookmarkedCount = questionIds.filter((id) => answers[id]?.bookmarked).length;

  return (
    <div className="flex flex-col h-[calc(100vh-64px)] overflow-hidden bg-background">
      <CbtWorkspaceHeader
        sessionId={session.id}
        variantCode={session.variantCode}
        examTitle={examTitle}
        isProctoring={isProctoring}
        isFullscreen={isFullscreen}
        violationCount={violationCount}
        remainingSeconds={remainingSeconds}
        isSaving={isSaving}
        syncError={syncError}
        dirtyCount={dirtyCount}
        lastSavedTime={lastSavedTime}
        submitError={submitError}
        isBookmarked={currentAnswer.bookmarked}
        onExitLobby={onExitLobby}
        onRequestFullscreen={() => void handleRequestFullscreen()}
        onSyncDirty={() => void syncAllDirtyAnswers()}
        onRetrySubmit={() => void handleSubmitExam()}
        onToggleBookmark={handleToggleBookmark}
        onOpenSubmitModal={() => setShowSubmitModal(true)}
      />

      <div className="flex-1 flex overflow-hidden">
        <div className="flex-1 overflow-y-auto p-3 sm:p-6 flex flex-col justify-between min-w-0">
          <CbtQuestionStage
            totalQuestions={questionIds.length}
            currentIndex={currentIndex}
            currentQuestion={currentQuestion}
            currentAnswer={currentAnswer}
            loadingQuestion={loadingQuestion}
            questionLoadError={questionLoadError}
            answeredCount={answeredCount}
            audioKey={audioKey}
            audioPlayCounts={audioPlayCounts}
            onExitLobby={onExitLobby}
            onRetryQuestion={() => {
              setQuestionLoadError(null);
              setRetryToken((t) => t + 1);
            }}
            onOpenMobilePalette={() => setMobilePaletteOpen(true)}
            onIncrementAudioPlay={handleIncrementAudioPlay}
            onSelectOption={handleSelectOption}
            onToggleTrueFalse={handleToggleTrueFalse}
            onMatchingChange={handleMatchingChange}
            onShortAnswerChange={handleShortAnswerChange}
            onShortAnswerBlur={() => persistIfDirty(currentQId)}
          />

          {/* Bottom Navigation Buttons */}
          <div className="max-w-5xl mx-auto w-full pt-4 mt-6 border-t border-outline-variant/30 flex items-center justify-between gap-2">
            <button
              type="button"
              onClick={() => goToQuestion(currentIndex - 1)}
              disabled={currentIndex === 0}
              className="px-3 sm:px-4 py-2 rounded-xl border border-outline-variant/40 font-semibold text-xs text-on-surface hover:bg-surface-container-high transition-colors disabled:opacity-40 flex items-center gap-1"
            >
              <span className="material-symbols-outlined text-[16px]">arrow_back</span>
              <span>Câu trước</span>
            </button>

            <button
              type="button"
              onClick={() => setMobilePaletteOpen(true)}
              className="lg:hidden px-3 py-2 rounded-xl bg-surface-container text-primary font-bold text-xs flex items-center gap-1"
            >
              <span className="material-symbols-outlined text-[16px]">grid_view</span>
              <span>
                {currentIndex + 1}/{questionIds.length}
              </span>
            </button>

            <div className="hidden lg:block text-xs text-outline font-medium">
              Câu {currentIndex + 1} của {questionIds.length}
            </div>

            <button
              type="button"
              onClick={() => goToQuestion(currentIndex + 1)}
              disabled={currentIndex === questionIds.length - 1}
              className="px-3 sm:px-4 py-2 rounded-xl bg-primary text-on-primary font-semibold text-xs hover:bg-primary/90 transition-colors disabled:opacity-40 flex items-center gap-1"
            >
              <span>Câu tiếp theo</span>
              <span className="material-symbols-outlined text-[16px]">arrow_forward</span>
            </button>
          </div>
        </div>

        <CbtQuestionPalette
          questionIds={questionIds}
          currentIndex={currentIndex}
          answers={answers}
          answeredCount={answeredCount}
          bookmarkedCount={bookmarkedCount}
          isSubmitting={isSubmitting}
          mobileOpen={mobilePaletteOpen}
          onCloseMobile={() => setMobilePaletteOpen(false)}
          onSelectQuestion={goToQuestion}
          onRequestSubmit={() => setShowSubmitModal(true)}
        />
      </div>

      <CbtSubmitModal
        isOpen={showSubmitModal}
        totalQuestions={questionIds.length}
        answeredCount={answeredCount}
        remainingSeconds={remainingSeconds}
        isSubmitting={isSubmitting}
        onClose={() => setShowSubmitModal(false)}
        onConfirmSubmit={() => void handleSubmitExam()}
      />

      <CbtProctoringWarningModal
        warningModal={warningModal}
        onAcknowledge={dismissWarningAndReenter}
      />
    </div>
  );
};
