import { useEffect, useRef } from 'react';
import type { StudentQuestionContent } from '../../../types/student-cbt';

export interface UseCbtKeyboardShortcutsOptions {
  currentIndex: number;
  currentQuestion: StudentQuestionContent | null;
  showSubmitModal: boolean;
  isSubmitting: boolean;
  mobilePaletteOpen: boolean;
  onCloseSubmitModal: () => void;
  onCloseMobilePalette: () => void;
  onGoToQuestion: (index: number) => void;
  onToggleBookmark: () => void;
  onSelectOption: (optionId: number) => void;
}

export function useCbtKeyboardShortcuts({
  currentIndex,
  currentQuestion,
  showSubmitModal,
  isSubmitting,
  mobilePaletteOpen,
  onCloseSubmitModal,
  onCloseMobilePalette,
  onGoToQuestion,
  onToggleBookmark,
  onSelectOption
}: UseCbtKeyboardShortcutsOptions) {
  const currentIndexRef = useRef(currentIndex);
  const currentQuestionRef = useRef(currentQuestion);
  const onGoToQuestionRef = useRef(onGoToQuestion);
  const onToggleBookmarkRef = useRef(onToggleBookmark);
  const onSelectOptionRef = useRef(onSelectOption);
  const onCloseSubmitModalRef = useRef(onCloseSubmitModal);
  const onCloseMobilePaletteRef = useRef(onCloseMobilePalette);

  useEffect(() => {
    currentIndexRef.current = currentIndex;
    currentQuestionRef.current = currentQuestion;
    onGoToQuestionRef.current = onGoToQuestion;
    onToggleBookmarkRef.current = onToggleBookmark;
    onSelectOptionRef.current = onSelectOption;
    onCloseSubmitModalRef.current = onCloseSubmitModal;
    onCloseMobilePaletteRef.current = onCloseMobilePalette;
  });

  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (showSubmitModal && !isSubmitting) {
          onCloseSubmitModalRef.current();
          return;
        }
        if (mobilePaletteOpen) {
          onCloseMobilePaletteRef.current();
          return;
        }
      }

      const activeEl = document.activeElement as HTMLElement | null;
      const isInputFocused = Boolean(
        activeEl &&
          (activeEl.tagName === 'INPUT' ||
            activeEl.tagName === 'TEXTAREA' ||
            activeEl.tagName === 'SELECT' ||
            activeEl.isContentEditable)
      );
      if (isInputFocused) return;

      if (e.key === 'ArrowLeft') {
        e.preventDefault();
        onGoToQuestionRef.current(currentIndexRef.current - 1);
        return;
      }

      if (e.key === 'ArrowRight') {
        e.preventDefault();
        onGoToQuestionRef.current(currentIndexRef.current + 1);
        return;
      }

      if (e.key === 'f' || e.key === 'F') {
        e.preventDefault();
        onToggleBookmarkRef.current();
        return;
      }

      const q = currentQuestionRef.current;
      if (q && q.questionType === 'SINGLE_CHOICE' && q.options) {
        const optionIndex = ['1', '2', '3', '4'].indexOf(e.key);
        if (optionIndex >= 0 && q.options[optionIndex]) {
          e.preventDefault();
          onSelectOptionRef.current(q.options[optionIndex].id);
        }
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [showSubmitModal, isSubmitting, mobilePaletteOpen]);
}
