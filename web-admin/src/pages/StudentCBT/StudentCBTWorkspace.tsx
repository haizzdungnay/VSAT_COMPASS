import React, { useEffect, useState, useRef, useCallback, useMemo } from 'react';
import type {
  StudentSessionInfo,
  StudentQuestionContent,
  SaveSessionAnswerPayload
} from '../../types/student-cbt';
import {
  fetchSessionQuestion,
  saveSessionAnswer,
  submitStudentSession,
  reportSessionViolation,
  fetchSessionAnswers,
  fetchSessionAudioPlays,
  recordSessionAudioPlay,
  getLocalSessionAnswers,
  resolveMediaUrl
} from '../../services/api';
import {
  computeRemainingSeconds,
  formatCountdown,
  mergeAudioPlayCounts
} from '../../utils/cbt';
import { MathView } from '../../components/MathView';
import { MatchingQuestionPanel } from './MatchingQuestionPanel';

interface StudentCBTWorkspaceProps {
  session: StudentSessionInfo;
  examTitle: string;
  durationMinutes: number;
  onFinishSession: (submittedSession: StudentSessionInfo) => void;
  onExitLobby: () => void;
}

interface LocalAnswerState {
  selectedOptionId?: number;
  answerPayload?: Record<string, unknown>;
  bookmarked: boolean;
  isDirty: boolean;
}

interface ListeningAudioPlayerProps {
  audioKey?: string;
  audioUrl?: string | null;
  audioProtected?: boolean;
  durationSec?: number | null;
  maxPlays?: number | null;
  playCount: number;
  onIncrementPlay: () => Promise<string | undefined> | void;
}

const ListeningAudioPlayer: React.FC<ListeningAudioPlayerProps> = ({
  audioKey,
  audioUrl,
  audioProtected = false,
  durationSec = 120,
  maxPlays = 2,
  playCount,
  onIncrementPlay
}) => {
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const lastValidTimeRef = useRef<number>(0);
  const isRequestingPlayRef = useRef<boolean>(false);
  const [presignedSrc, setPresignedSrc] = useState<string>('');
  const [isPlaying, setIsPlaying] = useState<boolean>(false);
  const [isRequestingPlay, setIsRequestingPlay] = useState<boolean>(false);
  const [audioError, setAudioError] = useState<string | null>(null);
  const [currentTime, setCurrentTime] = useState<number>(0);
  const [duration, setDuration] = useState<number>(durationSec || 0);

  const effectiveSrc = resolveMediaUrl(presignedSrc || audioUrl || '') || '';
  const allowedPlays = maxPlays && maxPlays > 0 ? maxPlays : 2;
  const isExhausted = playCount >= allowedPlays;
  const isPlayButtonDisabled = (isExhausted && !isPlaying && currentTime === 0) || isRequestingPlay;

  const togglePlay = async () => {
    if (!audioRef.current) return;
    if (isRequestingPlayRef.current) return;
    if (isExhausted && !isPlaying && currentTime === 0) return;

    setAudioError(null);

    if (isPlaying) {
      audioRef.current.pause();
      setIsPlaying(false);
    } else {
      isRequestingPlayRef.current = true;
      setIsRequestingPlay(true);
      try {
        if (!effectiveSrc || currentTime === 0 || audioRef.current.ended) {
          const freshUrl = await onIncrementPlay();
          if (typeof freshUrl === 'string' && freshUrl.trim()) {
            const resolved = resolveMediaUrl(freshUrl) || freshUrl;
            setPresignedSrc(resolved);
            audioRef.current.src = resolved;
            audioRef.current.load();
          }
        }
        if (audioRef.current) {
          await audioRef.current.play();
          setIsPlaying(true);
        }
      } catch (err: unknown) {
        setIsPlaying(false);
        setAudioError(err instanceof Error ? err.message : 'Không thể phát tệp audio. Vui lòng thử lại.');
      } finally {
        isRequestingPlayRef.current = false;
        setIsRequestingPlay(false);
      }
    }
  };

  const handleTimeUpdate = () => {
    if (!audioRef.current) return;
    const curr = audioRef.current.currentTime;
    if (Math.abs(curr - lastValidTimeRef.current) > 1.5) {
      audioRef.current.currentTime = lastValidTimeRef.current;
    } else {
      lastValidTimeRef.current = curr;
      setCurrentTime(curr);
    }
  };

  const handleSeeking = () => {
    if (!audioRef.current) return;
    if (Math.abs(audioRef.current.currentTime - lastValidTimeRef.current) > 1.5) {
      audioRef.current.currentTime = lastValidTimeRef.current;
    }
  };

  const handleEnded = () => {
    setIsPlaying(false);
    setCurrentTime(0);
    lastValidTimeRef.current = 0;
    if (audioRef.current) {
      audioRef.current.currentTime = 0;
    }
  };

  const handleLoadedMetadata = () => {
    if (audioRef.current?.duration) {
      setDuration(audioRef.current.duration);
    }
  };

  const formatAudioTime = (sec: number) => {
    const m = Math.floor(sec / 60);
    const s = Math.floor(sec % 60);
    return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  };

  const progressPercent = duration > 0 ? Math.min(100, (currentTime / duration) * 100) : 0;

  return (
    <div className="p-4 rounded-xl border border-primary/30 bg-primary/5 space-y-3">
      <audio
        ref={audioRef}
        key={audioKey || effectiveSrc}
        src={effectiveSrc || undefined}
        onTimeUpdate={handleTimeUpdate}
        onSeeking={handleSeeking}
        onEnded={handleEnded}
        onLoadedMetadata={handleLoadedMetadata}
        onError={() => {
          setIsPlaying(false);
          setAudioError('Không thể phát tệp audio (liên kết có thể đã hết hạn, vui lòng thử lại hoặc tải lại trang).');
        }}
        preload={audioProtected ? 'none' : 'metadata'}
      />

      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
        <div className="flex items-center gap-2 flex-wrap">
          <span className="material-symbols-outlined text-primary text-[20px]">headphones</span>
          <span className="text-xs font-bold text-on-surface">Bài nghe Tiếng Anh (Listening Audio)</span>
          <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-surface border border-outline-variant/40 text-outline">
            Khóa tua nhanh (Seek-lock)
          </span>
        </div>

        <div className="flex items-center gap-1.5 self-start sm:self-auto">
          <span className={`text-xs font-bold px-2.5 py-0.5 rounded-full ${
            isExhausted
              ? 'bg-rose-100 text-rose-800'
              : 'bg-primary-container text-on-primary'
          }`}>
            Đã phát: {playCount}/{allowedPlays} lượt
          </span>
        </div>
      </div>

      <div className="space-y-1">
        <div className="w-full h-2 rounded-full bg-surface-container-high overflow-hidden relative cursor-not-allowed select-none" title="Thanh tiến trình bị khóa tua">
          <div
            className="h-full bg-primary rounded-full transition-all duration-150"
            style={{ width: `${progressPercent}%` }}
          />
        </div>
        <div className="flex justify-between text-[11px] font-mono text-outline">
          <span>{formatAudioTime(currentTime)}</span>
          <span>{formatAudioTime(duration)}</span>
        </div>
      </div>

      <div className="flex items-center justify-between gap-3 pt-1 flex-wrap">
        <button
          type="button"
          onClick={togglePlay}
          disabled={isPlayButtonDisabled}
          className={`px-4 py-2 rounded-xl text-xs font-bold transition-all flex items-center gap-2 shadow-sm ${
            isPlayButtonDisabled
              ? 'bg-surface-container-high text-outline cursor-not-allowed opacity-60'
              : isPlaying
              ? 'bg-amber-600 hover:bg-amber-700 text-white'
              : 'bg-primary hover:bg-primary/90 text-on-primary'
          }`}
        >
          <span className="material-symbols-outlined text-[18px]">
            {isExhausted && !isPlaying && currentTime === 0 ? 'volume_off' : isPlaying ? 'pause' : 'play_arrow'}
          </span>
          <span>
            {isRequestingPlay
              ? 'Đang tải audio...'
              : isExhausted && !isPlaying && currentTime === 0
              ? 'Đã hết lượt nghe cho phép'
              : isPlaying
              ? 'Tạm dừng bài nghe'
              : currentTime > 0
              ? 'Tiếp tục nghe'
              : playCount > 0
              ? 'Nghe lại bài'
              : 'Bắt đầu nghe'}
          </span>
        </button>

        {isExhausted && !isPlaying && currentTime === 0 ? (
          <span className="text-xs text-rose-700 font-semibold flex items-center gap-1">
            <span className="material-symbols-outlined text-[16px]">lock</span>
            Đã hết lượt nghe cho phép
          </span>
        ) : (
          <span className="text-[11px] text-outline hidden sm:inline">
            Thí sinh không thể kéo tua âm thanh theo quy chuẩn CBT
          </span>
        )}
      </div>

      {audioError && (
        <div className="text-xs text-rose-700 bg-rose-50 border border-rose-200 rounded-lg px-3 py-2 font-medium">
          {audioError}
        </div>
      )}
    </div>
  );
};

export const StudentCBTWorkspace: React.FC<StudentCBTWorkspaceProps> = ({
  session,
  examTitle,
  durationMinutes,
  onFinishSession,
  onExitLobby
}) => {
  const questionIds = useMemo(() => (
    session.orderedQuestionIds && session.orderedQuestionIds.length > 0
      ? session.orderedQuestionIds
      : []
  ), [session.orderedQuestionIds]);

  const [currentIndex, setCurrentIndex] = useState<number>(0);
  const [questionCache, setQuestionCache] = useState<Record<number, StudentQuestionContent>>({});
  const [questionLoadError, setQuestionLoadError] = useState<string | null>(null);
  const [retryToken, setRetryToken] = useState<number>(0);
  const [answers, setAnswers] = useState<Record<number, LocalAnswerState>>(() => {
    const local = getLocalSessionAnswers(session.id);
    const initial: Record<number, LocalAnswerState> = {};
    for (const [k, v] of Object.entries(local)) {
      const qId = Number(k);
      initial[qId] = {
        selectedOptionId: v.selectedOptionId,
        answerPayload: v.answerPayload,
        bookmarked: Boolean(v.bookmarked),
        isDirty: false
      };
    }
    return initial;
  });

  // Accurate remaining seconds from deadlineAt or startedAt + durationMinutes * 60
  const [remainingSeconds, setRemainingSeconds] = useState<number>(() =>
    computeRemainingSeconds(session, durationMinutes)
  );
  const [lastSavedTime, setLastSavedTime] = useState<string | null>(null);
  const [syncError, setSyncError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState<boolean>(false);
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [showSubmitModal, setShowSubmitModal] = useState<boolean>(false);
  const [mobilePaletteOpen, setMobilePaletteOpen] = useState<boolean>(false);

  // Per-question elapsed time tracking (replaces hardcoded 15s)
  const questionEnteredAtRef = useRef<number>(0);
  const questionElapsedRef = useRef<Record<number, number>>({});

  // Audio Listening Play Counts (persisted in sessionStorage & server-synced)
  const audioStorageKey = `vsat_audio_plays_${session.id}`;
  const [audioPlayCounts, setAudioPlayCounts] = useState<Record<string, number>>(() => {
    try {
      const raw = sessionStorage.getItem(`vsat_audio_plays_${session.id}`);
      return raw ? JSON.parse(raw) : {};
    } catch {
      return {};
    }
  });

  useEffect(() => {
    try {
      sessionStorage.setItem(audioStorageKey, JSON.stringify(audioPlayCounts));
    } catch {}
  }, [audioStorageKey, audioPlayCounts]);

  // Initial server session restore (answers & server-authoritative audio plays)
  useEffect(() => {
    let isMounted = true;

    fetchSessionAnswers(session.id)
      .then(serverAnswers => {
        if (!isMounted || !serverAnswers) return;
        setAnswers(prev => {
          const merged: Record<number, LocalAnswerState> = { ...prev };
          for (const [k, v] of Object.entries(serverAnswers)) {
            const qId = Number(k);
            merged[qId] = {
              selectedOptionId: v.selectedOptionId !== undefined ? v.selectedOptionId : prev[qId]?.selectedOptionId,
              answerPayload: v.answerPayload !== undefined ? v.answerPayload : prev[qId]?.answerPayload,
              bookmarked: v.bookmarked !== undefined ? v.bookmarked : (prev[qId]?.bookmarked ?? false),
              isDirty: prev[qId]?.isDirty ?? false
            };
          }
          return merged;
        });
      })
      .catch(err => console.warn('fetchSessionAnswers error:', err));

    fetchSessionAudioPlays(session.id)
      .then(serverPlays => {
        if (!isMounted || !serverPlays) return;
        setAudioPlayCounts(prev => mergeAudioPlayCounts(prev, serverPlays));
      })
      .catch(err => console.warn('fetchSessionAudioPlays error:', err));

    return () => {
      isMounted = false;
    };
  }, [session.id]);

  const handleIncrementAudioPlay = useCallback(async (key: string, maxPlays = 2): Promise<string | undefined> => {
    if (!key) return undefined;
    try {
      const res = await recordSessionAudioPlay(session.id, key);
      setAudioPlayCounts(prev => ({
        ...prev,
        [key]: res.playCount
      }));
      return res.audioUrl || undefined;
    } catch (err: any) {
      if (err?.status === 409) {
        setAudioPlayCounts(prev => ({
          ...prev,
          [key]: maxPlays
        }));
      }
      throw err;
    }
  }, [session.id]);

  // Proctoring / Anti-cheating Mode State (P4)
  const isProctoring = Boolean(session.proctoringEnabled) || session.mode === 'SCHEDULED_MOCK';
  const [violationCount, setViolationCount] = useState<number>(0);
  const [warningModal, setWarningModal] = useState<{ isOpen: boolean; message: string; count: number } | null>(null);
  const [isFullscreen, setIsFullscreen] = useState<boolean>(typeof document !== 'undefined' && Boolean(document.fullscreenElement));
  const [submitError, setSubmitError] = useState<string | null>(null);
  const lastViolationAtRef = useRef<number>(0);
  const violationCountRef = useRef<number>(0);

  const workerRef = useRef<Worker | null>(null);
  const answersRef = useRef<Record<number, LocalAnswerState>>({});
  useEffect(() => {
    answersRef.current = answers;
  }, [answers]);

  const currentQId = questionIds[currentIndex];
  const currentQuestion = questionCache[currentQId] || null;
  const currentAnswer = answers[currentQId] || { bookmarked: false, isDirty: false };
  const loadingQuestion = !questionCache[currentQId];
  const audioKey = currentQuestion?.questionGroup?.id
    ? `g:${currentQuestion.questionGroup.id}`
    : (currentQuestion ? `q:${currentQuestion.id}` : '');

  useEffect(() => {
    questionEnteredAtRef.current = Date.now();
  }, [currentQId]);

  const flushElapsedForQuestion = useCallback((qId: number): number => {
    const now = Date.now();
    const enteredAt = questionEnteredAtRef.current || now;
    const deltaSec = Math.max(0, Math.round((now - enteredAt) / 1000));
    if (qId === currentQId) {
      questionEnteredAtRef.current = now;
      questionElapsedRef.current[qId] = (questionElapsedRef.current[qId] || 0) + deltaSec;
    }
    return Math.max(1, questionElapsedRef.current[qId] || 1);
  }, [currentQId]);

  // 1. Web Worker Timer
  const handleSubmitExamRef = useRef<() => void>(() => {});

  useEffect(() => {
    const workerBlobCode = `
      let timer = null;
      self.onmessage = function(e) {
        if (e.data === 'start') {
          if (timer) clearInterval(timer);
          timer = setInterval(function() {
            self.postMessage('tick');
          }, 1000);
        } else if (e.data === 'stop') {
          if (timer) clearInterval(timer);
          timer = null;
        }
      };
    `;
    const blob = new Blob([workerBlobCode], { type: 'application/javascript' });
    const workerUrl = URL.createObjectURL(blob);
    const worker = new Worker(workerUrl);
    workerRef.current = worker;

    worker.onmessage = (e) => {
      if (e.data === 'tick') {
        setRemainingSeconds(prev => {
          if (prev <= 1) {
            worker.postMessage('stop');
            setTimeout(() => {
              handleSubmitExamRef.current();
            }, 0);
            return 0;
          }
          return prev - 1;
        });
      }
    };

    worker.postMessage('start');

    return () => {
      worker.postMessage('stop');
      worker.terminate();
      URL.revokeObjectURL(workerUrl);
      workerRef.current = null;
    };
  }, []);

  // 2. Load Question Content
  useEffect(() => {
    if (!currentQId) return;
    if (questionCache[currentQId]) return;

    let isMounted = true;
    fetchSessionQuestion(session.id, currentQId)
      .then(q => {
        if (!isMounted) return;
        if (q) {
          setQuestionLoadError(null);
          setQuestionCache(prev => ({ ...prev, [currentQId]: q }));
        } else {
          setQuestionLoadError(`Không tìm thấy nội dung câu hỏi #${currentQId}.`);
        }
      })
      .catch((err: unknown) => {
        if (!isMounted) return;
        setQuestionLoadError(err instanceof Error ? err.message : 'Không thể tải câu hỏi từ máy chủ.');
      });

    return () => {
      isMounted = false;
    };
  }, [currentQId, session.id, questionCache, retryToken]);

  // 3. Save Question Answer Function (never silently drops failed syncs!)
  const persistAnswer = useCallback(async (qId: number, state?: LocalAnswerState): Promise<boolean> => {
    const targetState = state || answersRef.current[qId];
    if (!targetState) return true;

    const spentSeconds = flushElapsedForQuestion(qId);
    const payload: SaveSessionAnswerPayload = {
      questionId: qId,
      selectedOptionId: targetState.selectedOptionId,
      answerPayload: targetState.answerPayload ?? {},
      bookmarked: targetState.bookmarked,
      timeSpentSeconds: spentSeconds
    };

    setIsSaving(true);
    try {
      const result = await saveSessionAnswer(session.id, payload);
      if (result.ok) {
        const now = new Date();
        const timeStr = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}:${String(now.getSeconds()).padStart(2, '0')}`;
        setLastSavedTime(timeStr);
        setSyncError(null);
        setAnswers(prev => {
          if (!prev[qId]) return prev;
          return {
            ...prev,
            [qId]: { ...prev[qId], isDirty: false }
          };
        });
        return true;
      }

      // Sync failed: keep isDirty: true and surface amber warning
      setSyncError(result.error || 'Chưa đồng bộ máy chủ — Đang lưu cục bộ');
      setAnswers(prev => {
        if (!prev[qId]) return prev;
        return {
          ...prev,
          [qId]: { ...prev[qId], isDirty: true }
        };
      });
      return false;
    } finally {
      setIsSaving(false);
    }
  }, [flushElapsedForQuestion, session.id]);

  const syncAllDirtyAnswers = useCallback(async (): Promise<boolean> => {
    const dirtyEntries = Object.entries(answersRef.current).filter(([, st]) => st.isDirty);
    if (dirtyEntries.length === 0) {
      setSyncError(null);
      return true;
    }
    let allOk = true;
    for (const [k, st] of dirtyEntries) {
      const ok = await persistAnswer(Number(k), st);
      if (!ok) allOk = false;
    }
    return allOk;
  }, [persistAnswer]);

  // 4. Retry ALL dirty answers every 15 seconds
  useEffect(() => {
    const interval = window.setInterval(() => {
      void syncAllDirtyAnswers();
    }, 15000);

    return () => window.clearInterval(interval);
  }, [syncAllDirtyAnswers]);

  // Auto-submit on time expiration (00:00) or user confirm
  const handleSubmitExam = useCallback(async () => {
    if (isSubmitting) return;
    setIsSubmitting(true);
    setSubmitError(null);
    try {
      await syncAllDirtyAnswers();
      const submitted = await submitStudentSession(session.id);
      onFinishSession(submitted);
    } catch (err: unknown) {
      setSubmitError(err instanceof Error ? err.message : 'Không thể nộp bài lên máy chủ. Vui lòng kiểm tra kết nối và thử lại.');
    } finally {
      setIsSubmitting(false);
    }
  }, [isSubmitting, syncAllDirtyAnswers, session.id, onFinishSession]);

  // Proctoring Violation Trigger & Actions (P4)
  const handleRequestFullscreen = useCallback(async () => {
    try {
      if (!document.fullscreenElement && document.documentElement.requestFullscreen) {
        await document.documentElement.requestFullscreen();
        setIsFullscreen(true);
      }
    } catch (err: unknown) {
      console.warn('Request fullscreen error:', err);
    }
  }, []);

  const triggerViolation = useCallback(async (violationType: string, details: string) => {
    if (!isProctoring) return;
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
      const res = await reportSessionViolation(session.id, {
        violationType,
        details
      });

      if (nextCount >= 3 || res.autoSubmitted) {
        setTimeout(() => {
          handleSubmitExamRef.current();
        }, 1200);
      }
    } catch (err: unknown) {
      console.warn('Report violation failed:', err);
      if (nextCount >= 3) {
        setTimeout(() => {
          handleSubmitExamRef.current();
        }, 1200);
      }
    }
  }, [isProctoring, session.id]);

  useEffect(() => {
    if (!isProctoring) return;

    const handleVisibilityChange = () => {
      if (document.hidden) {
        triggerViolation('TAB_SWITCHED', 'Thí sinh đã chuyển tab hoặc ẩn trình duyệt bài thi.');
      }
    };

    const handleBlur = () => {
      triggerViolation('FOCUS_LOST', 'Thí sinh đã rời tiêu điểm cửa sổ làm bài sang ứng dụng khác.');
    };

    const handleFullscreenChange = () => {
      const isFull = Boolean(document.fullscreenElement);
      setIsFullscreen(isFull);
      if (!isFull) {
        triggerViolation('FULLSCREEN_EXITED', 'Thí sinh đã thoát khỏi chế độ toàn màn hình.');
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

  // 5. Handlers for Question Types
  const handleSelectOption = (optId: number) => {
    const updated: LocalAnswerState = {
      ...currentAnswer,
      selectedOptionId: optId,
      isDirty: true
    };
    setAnswers(prev => ({ ...prev, [currentQId]: updated }));
    void persistAnswer(currentQId, updated);
  };

  const handleToggleTrueFalse = (itemKey: string, val: boolean) => {
    const existingPayload = (currentAnswer.answerPayload as Record<string, boolean>) || {};
    const updatedPayload = {
      ...existingPayload,
      [itemKey]: val
    };
    const updated: LocalAnswerState = {
      ...currentAnswer,
      answerPayload: updatedPayload,
      isDirty: true
    };
    setAnswers(prev => ({ ...prev, [currentQId]: updated }));
    void persistAnswer(currentQId, updated);
  };

  const handleShortAnswerChange = (text: string) => {
    const trimmed = text.trim();
    const updated: LocalAnswerState = {
      ...currentAnswer,
      answerPayload: trimmed.length > 0 ? { value: text } : {},
      isDirty: true
    };
    setAnswers(prev => ({ ...prev, [currentQId]: updated }));
    if (trimmed.length === 0) {
      void persistAnswer(currentQId, updated);
    }
  };

  const handleMatchingChange = (nextMatching: Record<string, string>) => {
    const hasPairs = Object.values(nextMatching).some(
      v => typeof v === 'string' && v.trim().length > 0
    );
    const updated: LocalAnswerState = {
      ...currentAnswer,
      answerPayload: hasPairs ? nextMatching : {},
      isDirty: true
    };
    setAnswers(prev => ({ ...prev, [currentQId]: updated }));
    void persistAnswer(currentQId, updated);
  };

  const handleToggleBookmark = () => {
    const updated: LocalAnswerState = {
      ...currentAnswer,
      bookmarked: !currentAnswer.bookmarked,
      isDirty: true
    };
    setAnswers(prev => ({ ...prev, [currentQId]: updated }));
    void persistAnswer(currentQId, updated);
  };

  // Switch questions
  const goToQuestion = (index: number) => {
    if (index < 0 || index >= questionIds.length) return;
    if (currentQId) {
      flushElapsedForQuestion(currentQId);
      if (answersRef.current[currentQId]?.isDirty) {
        void persistAnswer(currentQId, answersRef.current[currentQId]);
      }
    }
    questionEnteredAtRef.current = Date.now();
    setCurrentIndex(index);
    setMobilePaletteOpen(false);
  };

  // 6. Keyboard Shortcuts using stable refs
  const currentIndexRef = useRef(currentIndex);
  const currentQuestionRef = useRef(currentQuestion);
  const goToQuestionRef = useRef(goToQuestion);
  const handleToggleBookmarkRef = useRef(handleToggleBookmark);
  const handleSelectOptionRef = useRef(handleSelectOption);

  useEffect(() => {
    handleSubmitExamRef.current = handleSubmitExam;
    currentIndexRef.current = currentIndex;
    currentQuestionRef.current = currentQuestion;
    goToQuestionRef.current = goToQuestion;
    handleToggleBookmarkRef.current = handleToggleBookmark;
    handleSelectOptionRef.current = handleSelectOption;
  });

  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (showSubmitModal && !isSubmitting) {
          setShowSubmitModal(false);
          return;
        }
        if (mobilePaletteOpen) {
          setMobilePaletteOpen(false);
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
        goToQuestionRef.current(currentIndexRef.current - 1);
        return;
      }

      if (e.key === 'ArrowRight') {
        e.preventDefault();
        goToQuestionRef.current(currentIndexRef.current + 1);
        return;
      }

      if (e.key === 'f' || e.key === 'F') {
        e.preventDefault();
        handleToggleBookmarkRef.current();
        return;
      }

      const q = currentQuestionRef.current;
      if (q && q.questionType === 'SINGLE_CHOICE' && q.options) {
        if (e.key === '1' && q.options[0]) {
          e.preventDefault();
          handleSelectOptionRef.current(q.options[0].id);
        } else if (e.key === '2' && q.options[1]) {
          e.preventDefault();
          handleSelectOptionRef.current(q.options[1].id);
        } else if (e.key === '3' && q.options[2]) {
          e.preventDefault();
          handleSelectOptionRef.current(q.options[2].id);
        } else if (e.key === '4' && q.options[3]) {
          e.preventDefault();
          handleSelectOptionRef.current(q.options[3].id);
        }
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [showSubmitModal, isSubmitting, mobilePaletteOpen]);

  const isQuestionAnswered = (qId: number) => {
    const ans = answers[qId];
    if (!ans) return false;
    if (ans.selectedOptionId !== undefined) return true;
    if (ans.answerPayload) {
      if (typeof ans.answerPayload.value === 'string') {
        return ans.answerPayload.value.trim().length > 0;
      }
      return Object.values(ans.answerPayload).some(val =>
        typeof val === 'string' ? val.trim().length > 0 : val !== undefined && val !== null
      );
    }
    return false;
  };

  const answeredCount = questionIds.filter(id => isQuestionAnswered(id)).length;
  const bookmarkedCount = questionIds.filter(id => answers[id]?.bookmarked).length;
  const dirtyCount = Object.values(answers).filter(a => a.isDirty).length;

  const renderPaletteContent = () => (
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
            const answered = isQuestionAnswered(qId);
            const bookmarked = answers[qId]?.bookmarked;

            return (
              <button
                key={qId}
                type="button"
                onClick={() => goToQuestion(idx)}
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
          onClick={() => {
            setMobilePaletteOpen(false);
            setShowSubmitModal(true);
          }}
          disabled={isSubmitting}
          className="w-full py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-label-md text-sm font-bold transition-all shadow-sm flex items-center justify-center gap-1.5 disabled:opacity-50"
        >
          <span className="material-symbols-outlined text-[18px]">verified</span>
          <span>Nộp bài thi</span>
        </button>
      </div>
    </>
  );

  return (
    <div className="flex flex-col h-[calc(100vh-64px)] overflow-hidden bg-background">
      {/* Proctoring Non-fullscreen Banner Alert */}
      {isProctoring && !isFullscreen && (
        <div className="bg-rose-600 text-white px-4 sm:px-6 py-2 text-xs font-semibold flex flex-wrap items-center justify-between gap-2 flex-shrink-0 shadow-sm z-30">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">fullscreen_exit</span>
            <span>Chế độ Giám sát nghiêm ngặt (Proctoring): Bạn phải duy trì toàn màn hình trong suốt thời gian làm bài.</span>
          </div>
          <button
            type="button"
            onClick={handleRequestFullscreen}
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
            onClick={() => void syncAllDirtyAnswers()}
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
            onClick={() => void handleSubmitExam()}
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
              <span>Phiên #{session.id}</span>
              {session.variantCode && (
                <>
                  <span>•</span>
                  <span className="font-mono font-bold text-primary">Mã đề {session.variantCode}</span>
                </>
              )}
              <span className="hidden sm:inline">•</span>
              <span className="hidden sm:inline font-medium text-emerald-700">Chế độ thi CBT</span>
              {isProctoring && (
                <span className={`font-bold px-1.5 py-0.5 rounded-full flex items-center gap-1 ${
                  violationCount > 0 ? 'bg-rose-100 text-rose-800' : 'bg-primary/10 text-primary'
                }`}>
                  <span className="material-symbols-outlined text-[13px]">security</span>
                  <span>{violationCount}/3</span>
                </span>
              )}
            </div>
          </div>
        </div>

        {/* Center: Timer & Auto-save Status */}
        <div className="flex items-center gap-2 sm:gap-4 flex-shrink-0">
          <div className={`flex items-center gap-1.5 px-2.5 sm:px-3 py-1 rounded-xl border font-mono tabular-nums text-xs sm:text-sm font-bold shadow-sm ${
            remainingSeconds <= 300
              ? 'bg-rose-50 text-rose-700 border-rose-500 ring-1 ring-rose-300'
              : 'bg-surface-container-high text-primary border-outline-variant/40'
          }`}>
            <span className="material-symbols-outlined text-[16px] sm:text-[18px]">alarm</span>
            <span>{formatCountdown(remainingSeconds)}</span>
          </div>

          <div className="hidden xl:flex items-center gap-1.5 text-xs text-on-surface-variant font-medium">
            {isSaving ? (
              <>
                <span className="material-symbols-outlined text-[15px] animate-spin text-primary">sync</span>
                <span>Đang lưu...</span>
              </>
            ) : syncError ? (
              <span className="text-amber-700 font-semibold flex items-center gap-1">
                <span className="material-symbols-outlined text-[15px]">cloud_off</span>
                <span>Chưa đồng bộ máy chủ — Đang lưu cục bộ</span>
              </span>
            ) : lastSavedTime ? (
              <>
                <span className="material-symbols-outlined text-[15px] text-emerald-600">cloud_done</span>
                <span>Đã lưu lúc {lastSavedTime}</span>
              </>
            ) : (
              <span>Tự động lưu mỗi 15s</span>
            )}
          </div>
        </div>

        {/* Right: Submit Button & Controls */}
        <div className="flex items-center gap-1.5 sm:gap-2.5 flex-shrink-0">
          {isProctoring && (
            <button
              type="button"
              onClick={handleRequestFullscreen}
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
            onClick={handleToggleBookmark}
            className={`flex items-center gap-1 px-2 sm:px-3 py-1.5 rounded-lg text-xs font-semibold border transition-colors ${
              currentAnswer.bookmarked
                ? 'bg-amber-100 text-amber-900 border-amber-300'
                : 'bg-surface text-outline border-outline-variant/40 hover:bg-surface-container-high'
            }`}
            title="Đánh dấu câu hỏi (F)"
          >
            <span className="material-symbols-outlined text-[16px]">
              {currentAnswer.bookmarked ? 'bookmark' : 'bookmark_border'}
            </span>
            <span className="hidden md:inline">Đánh dấu (F)</span>
          </button>

          <button
            type="button"
            onClick={() => setShowSubmitModal(true)}
            className="px-3 sm:px-4 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white font-label-md text-xs font-bold transition-all shadow-sm flex items-center gap-1"
          >
            <span className="material-symbols-outlined text-[16px]">send</span>
            <span>Nộp bài</span>
          </button>
        </div>
      </div>

      {/* Main Workspace Layout: Question Area + Responsive Palette */}
      <div className="flex-1 flex overflow-hidden">
        {/* Left/Center Workspace */}
        <div className="flex-1 overflow-y-auto p-3 sm:p-6 flex flex-col justify-between min-w-0">
          {questionIds.length === 0 ? (
            <div className="flex-1 flex flex-col items-center justify-center text-center space-y-3">
              <span className="material-symbols-outlined text-4xl text-rose-500">error</span>
              <p className="text-sm font-semibold text-on-surface">Phiên thi chưa có danh sách câu hỏi hợp lệ.</p>
              <button
                type="button"
                onClick={onExitLobby}
                className="px-4 py-2 rounded-lg bg-primary text-on-primary text-xs font-bold"
              >
                Quay lại sảnh thi
              </button>
            </div>
          ) : questionLoadError && !currentQuestion ? (
            <div className="flex-1 flex flex-col items-center justify-center text-center space-y-3">
              <span className="material-symbols-outlined text-4xl text-rose-500">cloud_off</span>
              <p className="text-sm font-semibold text-rose-700">{questionLoadError}</p>
              <button
                type="button"
                onClick={() => {
                  setQuestionLoadError(null);
                  setRetryToken(t => t + 1);
                }}
                className="px-4 py-2 rounded-lg bg-primary text-on-primary text-xs font-bold"
              >
                Thử tải lại câu hỏi
              </button>
            </div>
          ) : loadingQuestion || !currentQuestion ? (
            <div className="flex-1 flex flex-col items-center justify-center text-outline space-y-2">
              <span className="material-symbols-outlined text-4xl animate-spin text-primary">sync</span>
              <p className="text-sm">Đang tải nội dung câu hỏi #{currentIndex + 1}...</p>
            </div>
          ) : (
            <div className="space-y-5 max-w-5xl mx-auto w-full">
              {/* Question Header & Mobile Palette Button */}
              <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-outline-variant/30">
                <div className="flex items-center gap-2 flex-wrap">
                  <span className="px-3 py-1 rounded-lg bg-primary text-on-primary font-bold text-xs sm:text-sm shadow-sm">
                    Câu {currentIndex + 1} / {questionIds.length}
                  </span>
                  <span className="text-xs font-mono px-2 py-0.5 rounded bg-surface-container-high text-outline">
                    {currentQuestion.questionCode}
                  </span>
                  <span className="text-xs font-semibold px-2 py-0.5 rounded bg-primary-container text-on-primary">
                    {currentQuestion.questionType === 'SINGLE_CHOICE'
                      ? 'Trắc nghiệm 4 lựa chọn'
                      : currentQuestion.questionType === 'TRUE_FALSE'
                      ? 'Đúng / Sai 4 ý'
                      : currentQuestion.questionType === 'MATCHING'
                      ? 'Ghép hợp (Cột A - B)'
                      : 'Trả lời ngắn'}
                  </span>
                </div>

                <div className="flex items-center gap-2">
                  {/* Mobile / Tablet Question Palette Trigger */}
                  <button
                    type="button"
                    onClick={() => setMobilePaletteOpen(true)}
                    className="lg:hidden px-3 py-1.5 rounded-lg bg-primary/10 text-primary border border-primary/30 text-xs font-bold flex items-center gap-1.5"
                  >
                    <span className="material-symbols-outlined text-[16px]">apps</span>
                    <span>Bảng câu hỏi ({answeredCount}/{questionIds.length})</span>
                  </button>

                  <div className="hidden lg:flex items-center gap-2 text-[11px] text-outline">
                    <span>Phím tắt:</span>
                    <kbd className="px-1.5 py-0.5 rounded bg-surface-container-high border text-on-surface">←</kbd>
                    <kbd className="px-1.5 py-0.5 rounded bg-surface-container-high border text-on-surface">→</kbd>
                    <span>Chuyển câu</span>
                    {currentQuestion.questionType === 'SINGLE_CHOICE' && (
                      <>
                        <kbd className="px-1.5 py-0.5 rounded bg-surface-container-high border text-on-surface">1..4</kbd>
                        <span>Chọn A-D</span>
                      </>
                    )}
                    <kbd className="px-1.5 py-0.5 rounded bg-surface-container-high border text-on-surface">F</kbd>
                    <span>Cờ</span>
                  </div>
                </div>
              </div>

              {/* Split-pane Reading Layout if Question Group is present */}
              {currentQuestion.questionGroup ? (
                <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
                  {/* Left Column: Passage / Group Content */}
                  <div className="lg:col-span-6 p-4 sm:p-5 rounded-2xl bg-surface-container-lowest border border-outline-variant/40 space-y-4 max-h-[62vh] overflow-y-auto">
                    <div className="flex items-center gap-2 text-primary font-bold text-xs uppercase tracking-wide">
                      <span className="material-symbols-outlined text-[18px]">menu_book</span>
                      <span>{currentQuestion.questionGroup.title || 'Ngữ liệu chung'}</span>
                    </div>

                    {(currentQuestion.audioUrl || currentQuestion.questionGroup.audioUrl || currentQuestion.questionGroup.audioProtected) && (
                      <ListeningAudioPlayer
                        key={audioKey}
                        audioKey={audioKey}
                        audioUrl={currentQuestion.audioUrl || currentQuestion.questionGroup.audioUrl || ''}
                        audioProtected={Boolean(currentQuestion.questionGroup.audioProtected)}
                        durationSec={currentQuestion.audioDurationSec || currentQuestion.questionGroup.audioDurationSec}
                        maxPlays={currentQuestion.maxPlays || currentQuestion.questionGroup.maxPlays}
                        playCount={audioPlayCounts[audioKey] || 0}
                        onIncrementPlay={() => handleIncrementAudioPlay(audioKey, currentQuestion.maxPlays || currentQuestion.questionGroup?.maxPlays || 2)}
                      />
                    )}

                    <div className="text-sm leading-relaxed text-on-surface">
                      <MathView content={currentQuestion.questionGroup.passageText || ''} />
                    </div>

                    {currentQuestion.questionGroup.imageUrl && (
                      <img
                        src={resolveMediaUrl(currentQuestion.questionGroup.imageUrl) || currentQuestion.questionGroup.imageUrl}
                        alt="Hình minh họa ngữ liệu"
                        className="max-h-64 max-w-full rounded-xl border border-outline-variant/30 object-contain bg-white"
                      />
                    )}
                  </div>

                  {/* Right Column: Question Content & Answering Area */}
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

                    {renderAnswerWidget()}
                  </div>
                </div>
              ) : (
                /* Standard Single Column Layout */
                <div className="p-4 sm:p-6 rounded-2xl bg-surface-container-lowest border border-outline-variant/40 space-y-5">
                  {currentQuestion.audioUrl && (
                    <ListeningAudioPlayer
                      key={audioKey}
                      audioKey={audioKey}
                      audioUrl={currentQuestion.audioUrl}
                      durationSec={currentQuestion.audioDurationSec}
                      maxPlays={currentQuestion.maxPlays}
                      playCount={audioPlayCounts[audioKey] || 0}
                      onIncrementPlay={() => handleIncrementAudioPlay(audioKey, currentQuestion.maxPlays || 2)}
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

                  {renderAnswerWidget()}
                </div>
              )}
            </div>
          )}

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
              <span>{currentIndex + 1}/{questionIds.length}</span>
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

        {/* Desktop Right Sidebar: Question Palette */}
        <aside className="hidden lg:flex w-72 bg-surface-container-lowest border-l border-outline-variant/30 p-4 flex-col justify-between flex-shrink-0">
          {renderPaletteContent()}
        </aside>
      </div>

      {/* Mobile / Tablet Slide-over Question Palette Drawer */}
      {mobilePaletteOpen && (
        <div
          className="fixed inset-0 z-50 lg:hidden bg-black/50 flex justify-end"
          onClick={(e) => {
            if (e.target === e.currentTarget) setMobilePaletteOpen(false);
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
                  onClick={() => setMobilePaletteOpen(false)}
                  className="p-1.5 rounded-lg text-outline hover:bg-surface-container"
                  aria-label="Đóng bảng câu hỏi"
                >
                  <span className="material-symbols-outlined text-[20px]">close</span>
                </button>
              </div>
              {renderPaletteContent()}
            </div>
          </div>
        </div>
      )}

      {/* Confirmation Submit Modal */}
      {showSubmitModal && (
        <div
          className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4"
          onClick={(e) => {
            if (e.target === e.currentTarget && !isSubmitting) setShowSubmitModal(false);
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="cbt-submit-modal-title"
            className="bg-surface-container-lowest rounded-2xl p-6 max-w-md w-full border border-outline-variant/40 shadow-xl space-y-4"
          >
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-xl bg-amber-100 text-amber-800 flex items-center justify-center">
                <span className="material-symbols-outlined text-[24px]">help</span>
              </div>
              <div>
                <h3 id="cbt-submit-modal-title" className="font-headline-sm font-bold text-base text-on-surface">
                  Xác nhận nộp bài thi
                </h3>
                <p className="text-xs text-on-surface-variant">
                  Bạn có chắc chắn muốn kết thúc bài làm và gửi kết quả chấm điểm?
                </p>
              </div>
            </div>

            <div className="p-3.5 rounded-xl bg-surface-container-low space-y-1.5 text-xs">
              <div className="flex justify-between">
                <span className="text-outline">Tổng số câu hỏi:</span>
                <span className="font-bold text-on-surface">{questionIds.length} câu</span>
              </div>
              <div className="flex justify-between">
                <span className="text-outline">Đã trả lời:</span>
                <span className="font-bold text-emerald-700">{answeredCount} câu</span>
              </div>
              <div className="flex justify-between">
                <span className="text-outline">Chưa trả lời:</span>
                <span className="font-bold text-rose-600">{questionIds.length - answeredCount} câu</span>
              </div>
              <div className="flex justify-between">
                <span className="text-outline">Thời gian còn lại:</span>
                <span className="font-bold text-primary">{formatCountdown(remainingSeconds)}</span>
              </div>
            </div>

            <div className="flex items-center justify-end gap-3 pt-2">
              <button
                type="button"
                onClick={() => setShowSubmitModal(false)}
                disabled={isSubmitting}
                className="px-4 py-2 rounded-xl text-xs font-semibold text-outline hover:bg-surface-container-high transition-colors"
              >
                Tiếp tục làm bài
              </button>
              <button
                type="button"
                onClick={() => void handleSubmitExam()}
                disabled={isSubmitting}
                className="px-5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold transition-all shadow-sm flex items-center gap-1.5 disabled:opacity-50"
              >
                {isSubmitting ? (
                  <>
                    <span className="material-symbols-outlined text-[16px] animate-spin">sync</span>
                    <span>Đang nộp...</span>
                  </>
                ) : (
                  <>
                    <span className="material-symbols-outlined text-[16px]">check_circle</span>
                    <span>Xác nhận nộp bài</span>
                  </>
                )}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Proctoring Violation Warning Modal (P4) */}
      {warningModal && warningModal.isOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <div
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="proctoring-warning-modal-title"
            className="bg-surface-container-lowest rounded-2xl p-6 max-w-md w-full border-2 border-rose-500 shadow-2xl space-y-4"
          >
            <div className="flex items-center gap-3">
              <div className="w-12 h-12 rounded-xl bg-rose-100 text-rose-600 flex items-center justify-center flex-shrink-0">
                <span className="material-symbols-outlined text-[30px]" aria-hidden="true">warning</span>
              </div>
              <div>
                <h3 id="proctoring-warning-modal-title" className="font-headline-sm font-bold text-base text-rose-700">
                  Cảnh báo vi phạm quy chế thi ({warningModal.count}/3)
                </h3>
                <p className="text-xs text-on-surface-variant font-medium">
                  Rời khỏi màn hình làm bài!
                </p>
              </div>
            </div>

            <div className="p-3.5 rounded-xl bg-rose-50 border border-rose-200 text-xs text-rose-950 space-y-2">
              <p className="font-medium leading-relaxed">{warningModal.message}</p>
              <p className="text-[11px] text-rose-800 font-semibold">
                Quy chế kỳ thi trực tuyến: Mỗi bài thi chỉ cho phép tối đa 2 lần cảnh báo vi phạm. Lần thứ 3 sẽ kích hoạt nộp bài tự động cưỡng chế.
              </p>
            </div>

            {warningModal.count >= 3 ? (
              <div className="p-3.5 rounded-xl bg-rose-600 text-white text-center font-bold text-xs space-y-1 shadow-md">
                <div className="text-sm">ĐÃ ĐẠT GIỚI HẠN VI PHẠM (3/3)</div>
                <div className="text-[11px] font-normal text-rose-100 flex items-center justify-center gap-1.5 pt-0.5">
                  <span className="material-symbols-outlined text-[16px] animate-spin">sync</span>
                  <span>Hệ thống đang tự động nộp bài cưỡng chế...</span>
                </div>
              </div>
            ) : (
              <div className="pt-2">
                <button
                  type="button"
                  onClick={() => {
                    setWarningModal(null);
                    void handleRequestFullscreen();
                  }}
                  className="w-full py-2.5 px-4 rounded-xl bg-rose-600 hover:bg-rose-700 text-white font-bold text-xs transition-colors shadow-sm flex items-center justify-center gap-2"
                >
                  <span className="material-symbols-outlined text-[18px]">fullscreen</span>
                  <span>Tôi đã hiểu và cam kết quay lại bài thi ngay</span>
                </button>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );

  function renderAnswerWidget() {
    if (!currentQuestion) return null;

    if (currentQuestion.questionType === 'SINGLE_CHOICE') {
      const options = currentQuestion.options || [];
      return (
        <div className="space-y-3 pt-2">
          {options.map((opt, optIndex) => {
            const isSelected = currentAnswer.selectedOptionId === opt.id;
            const shortcutKey = optIndex + 1;

            return (
              <button
                key={opt.id}
                type="button"
                onClick={() => handleSelectOption(opt.id)}
                className={`w-full p-3.5 sm:p-4 rounded-xl border text-left transition-all flex items-start gap-3 ${
                  isSelected
                    ? 'border-primary bg-primary/10 ring-1 ring-primary text-on-surface shadow-sm'
                    : 'border-outline-variant/40 bg-surface-container-lowest hover:bg-surface-container-high text-on-surface'
                }`}
              >
                <div
                  className={`w-7 h-7 rounded-lg flex items-center justify-center font-bold text-xs flex-shrink-0 transition-colors ${
                    isSelected
                      ? 'bg-primary text-on-primary'
                      : 'bg-surface-container-high text-outline'
                  }`}
                >
                  {opt.optionLabel || String.fromCharCode(65 + optIndex)}
                </div>
                <div className="flex-1 text-sm md:text-base leading-relaxed pt-0.5 space-y-2 min-w-0">
                  <MathView content={opt.optionText} />
                  {opt.imageUrl && (
                    <img
                      src={resolveMediaUrl(opt.imageUrl) || opt.imageUrl}
                      alt={`Hình minh họa phương án ${opt.optionLabel || String.fromCharCode(65 + optIndex)}`}
                      className="max-h-40 max-w-full rounded-lg border border-outline-variant/30 object-contain bg-white"
                    />
                  )}
                </div>
                <span className="hidden sm:inline-block text-[10px] font-mono text-outline px-1.5 py-0.5 rounded bg-surface-container-low border border-outline-variant/30 flex-shrink-0">
                  Phím {shortcutKey}
                </span>
              </button>
            );
          })}
        </div>
      );
    }

    if (currentQuestion.questionType === 'TRUE_FALSE') {
      const items =
        Array.isArray(currentQuestion.trueFalseItems) && currentQuestion.trueFalseItems.length > 0
          ? currentQuestion.trueFalseItems
          : Array.isArray(currentQuestion.options) && currentQuestion.options.length > 0
          ? currentQuestion.options.map((opt, idx) => ({
              key: (opt.optionLabel || String.fromCharCode(97 + idx)).toLowerCase(),
              text: opt.optionText
            }))
          : [];

      if (items.length === 0) {
        return (
          <div className="p-4 rounded-xl bg-amber-50 border border-amber-200 text-amber-900 text-xs font-medium flex items-start gap-2">
            <span className="material-symbols-outlined text-[18px] text-amber-700 flex-shrink-0">warning</span>
            <span>
              Dữ liệu các mệnh đề Đúng/Sai của câu hỏi này chưa được tải đầy đủ từ máy chủ. Vui lòng thử tải lại trang hoặc báo cáo sự cố sau khi nộp bài.
            </span>
          </div>
        );
      }

      const tfPayload = (currentAnswer.answerPayload as Record<string, boolean>) || {};

      return (
        <div className="space-y-3 pt-2">
          <div className="text-xs text-outline italic">
            Quy chuẩn chấm lũy tiến V-SAT: Đúng 1 ý (1đ), 2 ý (2đ), 3 ý (3đ), 4 ý (6đ)
          </div>

          <div className="divide-y divide-outline-variant/30 border border-outline-variant/40 rounded-xl overflow-hidden bg-surface-container-lowest">
            {items.map(item => {
              const currentVal = tfPayload[item.key];

              return (
                <div key={item.key} className="p-3.5 sm:p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <div className="flex items-start gap-3 flex-1 min-w-0">
                    <span className="w-6 h-6 rounded-full bg-surface-container-high text-outline text-xs font-bold flex items-center justify-center flex-shrink-0 mt-0.5">
                      {item.key}
                    </span>
                    <div className="text-sm text-on-surface leading-relaxed min-w-0">
                      <MathView content={item.text} />
                    </div>
                  </div>

                  <div className="flex items-center gap-2 self-end sm:self-center flex-shrink-0">
                    <button
                      type="button"
                      onClick={() => handleToggleTrueFalse(item.key, true)}
                      className={`px-4 py-1.5 rounded-lg text-xs font-bold border transition-all ${
                        currentVal === true
                          ? 'bg-emerald-600 text-white border-emerald-600 shadow-sm'
                          : 'bg-surface-container-low text-outline border-outline-variant/40 hover:bg-emerald-50 hover:text-emerald-700'
                      }`}
                    >
                      Đúng
                    </button>
                    <button
                      type="button"
                      onClick={() => handleToggleTrueFalse(item.key, false)}
                      className={`px-4 py-1.5 rounded-lg text-xs font-bold border transition-all ${
                        currentVal === false
                          ? 'bg-rose-600 text-white border-rose-600 shadow-sm'
                          : 'bg-surface-container-low text-outline border-outline-variant/40 hover:bg-rose-50 hover:text-rose-700'
                      }`}
                    >
                      Sai
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      );
    }

    if (currentQuestion.questionType === 'MATCHING') {
      const matchingPayload = (currentAnswer.answerPayload as Record<string, string>) || {};
      return (
        <MatchingQuestionPanel
          question={currentQuestion}
          matchingPayload={matchingPayload}
          onChangeMatching={handleMatchingChange}
        />
      );
    }

    const shortVal = (currentAnswer.answerPayload?.value as string) || '';

    return (
      <div className="space-y-3 pt-2">
        <label className="block text-xs font-bold text-outline uppercase tracking-wide">
          Nhập câu trả lời ngắn (Đáp số)
        </label>
        <div className="relative max-w-md">
          <input
            type="text"
            value={shortVal}
            onChange={(e) => handleShortAnswerChange(e.target.value)}
            onBlur={() => {
              if (currentQId && answersRef.current[currentQId]?.isDirty) {
                void persistAnswer(currentQId, answersRef.current[currentQId]);
              }
            }}
            placeholder="Ví dụ: 12 hoặc 3.5 hoặc -4..."
            className="w-full px-4 py-3 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface font-mono text-base focus:border-primary focus:ring-2 focus:ring-primary/20 outline-none transition-all shadow-sm"
          />
        </div>
        <p className="text-xs text-on-surface-variant">
          Ghi chú: Thí sinh điền số nguyên hoặc số thập phân theo yêu cầu câu hỏi. Nhấn ra ngoài ô nhập để lưu ngay lên máy chủ.
        </p>
      </div>
    );
  }
};
