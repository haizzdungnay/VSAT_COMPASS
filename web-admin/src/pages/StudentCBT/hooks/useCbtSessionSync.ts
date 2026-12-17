import { useCallback, useEffect, useRef, useState } from 'react';
import type { SaveSessionAnswerPayload } from '../../../types/student-cbt';
import {
  ApiError,
  fetchSessionAnswers,
  fetchSessionAudioPlays,
  getLocalSessionAnswers,
  recordSessionAudioPlay,
  saveSessionAnswer
} from '../../../services/api';
import { mergeAudioPlayCounts } from '../../../utils/cbt';
import type { LocalAnswerState } from '../cbtWorkspaceTypes';

function readAudioPlaysFromStorage(storageKey: string): Record<string, number> {
  try {
    const raw = sessionStorage.getItem(storageKey);
    if (!raw) return {};
    const parsed: unknown = JSON.parse(raw);
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return parsed as Record<string, number>;
    }
    return {};
  } catch {
    return {};
  }
}

function writeAudioPlaysToStorage(storageKey: string, counts: Record<string, number>): boolean {
  try {
    sessionStorage.setItem(storageKey, JSON.stringify(counts));
    return true;
  } catch {
    return false;
  }
}

function getAnswerOrDefault(
  answersMap: Record<number, LocalAnswerState>,
  qId: number
): LocalAnswerState {
  return answersMap[qId] ?? { bookmarked: false, isDirty: false };
}

export function useCbtSessionSync(sessionId: number, currentQId?: number) {
  const [answers, setAnswers] = useState<Record<number, LocalAnswerState>>(() => {
    const local = getLocalSessionAnswers(sessionId);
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

  const audioStorageKey = `vsat_audio_plays_${sessionId}`;
  const [audioPlayCounts, setAudioPlayCounts] = useState<Record<string, number>>(() =>
    readAudioPlaysFromStorage(`vsat_audio_plays_${sessionId}`)
  );

  const [lastSavedTime, setLastSavedTime] = useState<string | null>(null);
  const [syncError, setSyncError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState<boolean>(false);

  const answersRef = useRef<Record<number, LocalAnswerState>>(answers);
  const questionEnteredAtRef = useRef<number>(0);
  const questionElapsedRef = useRef<Record<number, number>>({});

  useEffect(() => {
    answersRef.current = answers;
  }, [answers]);

  useEffect(() => {
    writeAudioPlaysToStorage(audioStorageKey, audioPlayCounts);
  }, [audioStorageKey, audioPlayCounts]);

  useEffect(() => {
    questionEnteredAtRef.current = Date.now();
  }, [currentQId]);

  // Initial server session restore (answers & server-authoritative audio plays)
  useEffect(() => {
    let isMounted = true;

    fetchSessionAnswers(sessionId)
      .then((serverAnswers) => {
        if (!isMounted || !serverAnswers) return;
        setAnswers((prev) => {
          const merged: Record<number, LocalAnswerState> = { ...prev };
          for (const [k, v] of Object.entries(serverAnswers)) {
            const qId = Number(k);
            merged[qId] = {
              selectedOptionId:
                v.selectedOptionId !== undefined ? v.selectedOptionId : prev[qId]?.selectedOptionId,
              answerPayload:
                v.answerPayload !== undefined ? v.answerPayload : prev[qId]?.answerPayload,
              bookmarked:
                v.bookmarked !== undefined ? v.bookmarked : (prev[qId]?.bookmarked ?? false),
              isDirty: prev[qId]?.isDirty ?? false
            };
          }
          return merged;
        });
      })
      .catch(() => undefined);

    fetchSessionAudioPlays(sessionId)
      .then((serverPlays) => {
        if (!isMounted || !serverPlays) return;
        setAudioPlayCounts((prev) => mergeAudioPlayCounts(prev, serverPlays));
      })
      .catch(() => undefined);

    return () => {
      isMounted = false;
    };
  }, [sessionId]);

  const flushElapsedForQuestion = useCallback(
    (qId: number): number => {
      const now = Date.now();
      const enteredAt = questionEnteredAtRef.current || now;
      const deltaSec = Math.max(0, Math.round((now - enteredAt) / 1000));
      if (qId === currentQId) {
        questionEnteredAtRef.current = now;
        questionElapsedRef.current[qId] = (questionElapsedRef.current[qId] || 0) + deltaSec;
      }
      return Math.max(1, questionElapsedRef.current[qId] || 1);
    },
    [currentQId]
  );

  const resetQuestionEnteredAt = useCallback(() => {
    questionEnteredAtRef.current = Date.now();
  }, []);

  const persistAnswer = useCallback(
    async (qId: number, state?: LocalAnswerState): Promise<boolean> => {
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
        const result = await saveSessionAnswer(sessionId, payload);
        if (result.ok) {
          const now = new Date();
          const timeStr = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}:${String(now.getSeconds()).padStart(2, '0')}`;
          setLastSavedTime(timeStr);
          setSyncError(null);
          setAnswers((prev) => {
            if (!prev[qId]) return prev;
            return {
              ...prev,
              [qId]: { ...prev[qId], isDirty: false }
            };
          });
          return true;
        }

        setSyncError(result.error || 'Chưa đồng bộ máy chủ — Đang lưu cục bộ');
        setAnswers((prev) => {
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
    },
    [flushElapsedForQuestion, sessionId]
  );

  const persistIfDirty = useCallback(
    (qId?: number) => {
      if (!qId) return;
      if (answersRef.current[qId]?.isDirty) {
        void persistAnswer(qId, answersRef.current[qId]);
      }
    },
    [persistAnswer]
  );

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

  // Retry ALL dirty answers every 15 seconds
  useEffect(() => {
    const interval = window.setInterval(() => {
      void syncAllDirtyAnswers();
    }, 15000);
    return () => window.clearInterval(interval);
  }, [syncAllDirtyAnswers]);

  const handleIncrementAudioPlay = useCallback(
    async (key: string, maxPlays = 2): Promise<string | undefined> => {
      if (!key) return undefined;
      try {
        const res = await recordSessionAudioPlay(sessionId, key);
        setAudioPlayCounts((prev) => ({
          ...prev,
          [key]: res.playCount
        }));
        return res.audioUrl || undefined;
      } catch (err: unknown) {
        if (err instanceof ApiError && err.status === 409) {
          setAudioPlayCounts((prev) => ({
            ...prev,
            [key]: maxPlays
          }));
        }
        throw err;
      }
    },
    [sessionId]
  );

  const commitAnswerUpdate = useCallback((qId: number, updated: LocalAnswerState) => {
    answersRef.current = { ...answersRef.current, [qId]: updated };
    setAnswers((prev) => ({ ...prev, [qId]: updated }));
  }, []);

  const handleSelectOption = useCallback(
    (optId: number) => {
      if (!currentQId) return;
      const updated: LocalAnswerState = {
        ...getAnswerOrDefault(answersRef.current, currentQId),
        selectedOptionId: optId,
        isDirty: true
      };
      commitAnswerUpdate(currentQId, updated);
      void persistAnswer(currentQId, updated);
    },
    [commitAnswerUpdate, currentQId, persistAnswer]
  );

  const handleToggleTrueFalse = useCallback(
    (itemKey: string, val: boolean) => {
      if (!currentQId) return;
      const base = getAnswerOrDefault(answersRef.current, currentQId);
      const existingPayload = (base.answerPayload as Record<string, boolean>) || {};
      const updated: LocalAnswerState = {
        ...base,
        answerPayload: { ...existingPayload, [itemKey]: val },
        isDirty: true
      };
      commitAnswerUpdate(currentQId, updated);
      void persistAnswer(currentQId, updated);
    },
    [commitAnswerUpdate, currentQId, persistAnswer]
  );

  const handleShortAnswerChange = useCallback(
    (text: string) => {
      if (!currentQId) return;
      const trimmed = text.trim();
      const updated: LocalAnswerState = {
        ...getAnswerOrDefault(answersRef.current, currentQId),
        answerPayload: trimmed.length > 0 ? { value: text } : {},
        isDirty: true
      };
      commitAnswerUpdate(currentQId, updated);
      if (trimmed.length === 0) {
        void persistAnswer(currentQId, updated);
      }
    },
    [commitAnswerUpdate, currentQId, persistAnswer]
  );

  const handleMatchingChange = useCallback(
    (nextMatching: Record<string, string>) => {
      if (!currentQId) return;
      const hasPairs = Object.values(nextMatching).some(
        (v) => typeof v === 'string' && v.trim().length > 0
      );
      const updated: LocalAnswerState = {
        ...getAnswerOrDefault(answersRef.current, currentQId),
        answerPayload: hasPairs ? nextMatching : {},
        isDirty: true
      };
      commitAnswerUpdate(currentQId, updated);
      void persistAnswer(currentQId, updated);
    },
    [commitAnswerUpdate, currentQId, persistAnswer]
  );

  const handleToggleBookmark = useCallback(() => {
    if (!currentQId) return;
    const base = getAnswerOrDefault(answersRef.current, currentQId);
    const updated: LocalAnswerState = {
      ...base,
      bookmarked: !base.bookmarked,
      isDirty: true
    };
    commitAnswerUpdate(currentQId, updated);
    void persistAnswer(currentQId, updated);
  }, [commitAnswerUpdate, currentQId, persistAnswer]);

  const dirtyCount = Object.values(answers).filter((a) => a.isDirty).length;

  return {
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
  };
}
