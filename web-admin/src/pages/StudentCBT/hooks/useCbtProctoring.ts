import { useCallback, useEffect, useRef, useState } from 'react';
import { reportSessionViolation } from '../../../services/api';
import type { ProctoringWarningState } from '../cbtWorkspaceTypes';

export interface UseCbtProctoringOptions {
  sessionId: number;
  isProctoring: boolean;
  onAutoSubmit: () => void;
}

export function useCbtProctoring({
  sessionId,
  isProctoring,
  onAutoSubmit
}: UseCbtProctoringOptions) {
  const [violationCount, setViolationCount] = useState<number>(0);
  const [warningModal, setWarningModal] = useState<ProctoringWarningState | null>(null);
  const [isFullscreen, setIsFullscreen] = useState<boolean>(
    typeof document !== 'undefined' && Boolean(document.fullscreenElement)
  );

  const mountedRef = useRef<boolean>(true);
  const lastViolationAtRef = useRef<number>(0);
  const violationCountRef = useRef<number>(0);
  const autoSubmittedRef = useRef<boolean>(false);
  const autoSubmitTimeoutRef = useRef<number | null>(null);
  const onAutoSubmitRef = useRef<() => void>(onAutoSubmit);

  useEffect(() => {
    onAutoSubmitRef.current = onAutoSubmit;
  });

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      if (autoSubmitTimeoutRef.current !== null) {
        window.clearTimeout(autoSubmitTimeoutRef.current);
        autoSubmitTimeoutRef.current = null;
      }
    };
  }, []);

  const scheduleAutoSubmit = useCallback(() => {
    if (!mountedRef.current || autoSubmittedRef.current || autoSubmitTimeoutRef.current !== null) {
      return;
    }
    autoSubmitTimeoutRef.current = window.setTimeout(() => {
      autoSubmitTimeoutRef.current = null;
      if (!mountedRef.current || autoSubmittedRef.current) {
        return;
      }
      autoSubmittedRef.current = true;
      onAutoSubmitRef.current();
    }, 1200);
  }, []);

  const handleRequestFullscreen = useCallback(async () => {
    try {
      if (!document.fullscreenElement && document.documentElement.requestFullscreen) {
        await document.documentElement.requestFullscreen();
        if (mountedRef.current) {
          setIsFullscreen(true);
        }
      }
    } catch {
      if (mountedRef.current) {
        setIsFullscreen(Boolean(document.fullscreenElement));
      }
    }
  }, []);

  const dismissWarningAndReenter = useCallback(() => {
    setWarningModal(null);
    void handleRequestFullscreen();
  }, [handleRequestFullscreen]);

  const triggerViolation = useCallback(
    async (violationType: string, details: string) => {
      if (!isProctoring || !mountedRef.current) return;
      const now = Date.now();
      if (now - lastViolationAtRef.current < 2500) {
        return;
      }
      lastViolationAtRef.current = now;

      const nextCount = violationCountRef.current + 1;
      violationCountRef.current = nextCount;
      setViolationCount(nextCount);

      setWarningModal({
        isOpen: true,
        message: details,
        count: nextCount
      });

      try {
        const res = await reportSessionViolation(sessionId, {
          violationType,
          details
        });
        if (!mountedRef.current) return;
        if (nextCount >= 3 || res.autoSubmitted) {
          scheduleAutoSubmit();
        }
      } catch {
        if (!mountedRef.current) return;
        if (nextCount >= 3) {
          scheduleAutoSubmit();
        }
      }
    },
    [isProctoring, scheduleAutoSubmit, sessionId]
  );

  useEffect(() => {
    if (!isProctoring) return;

    const handleVisibilityChange = () => {
      if (document.hidden) {
        void triggerViolation(
          'TAB_SWITCHED',
          'Thí sinh đã chuyển tab hoặc ẩn trình duyệt bài thi.'
        );
      }
    };

    const handleBlur = () => {
      void triggerViolation(
        'FOCUS_LOST',
        'Thí sinh đã rời tiêu điểm cửa sổ làm bài sang ứng dụng khác.'
      );
    };

    const handleFullscreenChange = () => {
      const isFull = Boolean(document.fullscreenElement);
      setIsFullscreen(isFull);
      if (!isFull) {
        void triggerViolation(
          'FULLSCREEN_EXITED',
          'Thí sinh đã thoát khỏi chế độ toàn màn hình.'
        );
      }
    };

    document.addEventListener('visibilitychange', handleVisibilityChange);
    window.addEventListener('blur', handleBlur);
    document.addEventListener('fullscreenchange', handleFullscreenChange);

    return () => {
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      window.removeEventListener('blur', handleBlur);
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
    };
  }, [isProctoring, triggerViolation]);

  return {
    violationCount,
    warningModal,
    isFullscreen,
    handleRequestFullscreen,
    dismissWarningAndReenter
  };
}
