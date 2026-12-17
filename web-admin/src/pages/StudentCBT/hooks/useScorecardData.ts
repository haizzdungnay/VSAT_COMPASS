import { useCallback, useEffect, useMemo, useState } from 'react';
import type {
  AiTutorMode,
  QuestionAnswerKeyItem,
  StudentQuestionContent,
  StudentSessionInfo,
  SubmitAnswerPayload,
  WeakTopicStat
} from '../../../types/student-cbt';
import {
  ApiError,
  fetchMyWeakTopics,
  fetchSessionAnswerKeys,
  fetchSessionAnswers,
  fetchSessionQuestion,
  fetchStudentSession,
  getLocalSessionAnswers,
  requestAiExplanation
} from '../../../services/api';
import { getErrorMessage } from '../../../utils/formatters';
import { buildStudentAnswerSummary, type AiExplanationState } from '../scorecardUtils';

export function useScorecardData(session: StudentSessionInfo) {
  const [refreshedSession, setRefreshedSession] = useState<StudentSessionInfo | null>(null);
  const currentSession =
    refreshedSession && refreshedSession.id === session.id ? refreshedSession : session;

  const [refreshingResult, setRefreshingResult] = useState<boolean>(false);
  const [refreshError, setRefreshError] = useState<string | null>(null);
  const [answerKeys, setAnswerKeys] = useState<QuestionAnswerKeyItem[]>([]);
  const [answersLocked, setAnswersLocked] = useState<boolean>(
    currentSession.answersReleased === false
  );
  const [questions, setQuestions] = useState<StudentQuestionContent[]>([]);
  const [studentAnswers, setStudentAnswers] = useState<Record<number, SubmitAnswerPayload>>(() =>
    getLocalSessionAnswers(session.id)
  );
  const [loading, setLoading] = useState<boolean>(() => currentSession.scoreReleased !== false);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [aiExplanations, setAiExplanations] = useState<Record<string, AiExplanationState>>({});
  const [activeAiMode, setActiveAiMode] = useState<Record<number, AiTutorMode>>({});
  const [weakTopics, setWeakTopics] = useState<WeakTopicStat[]>([]);

  const questionIds = useMemo(
    () =>
      currentSession.orderedQuestionIds && currentSession.orderedQuestionIds.length > 0
        ? currentSession.orderedQuestionIds
        : [],
    [currentSession.orderedQuestionIds]
  );

  const isScoreReleased = currentSession.scoreReleased !== false;
  const isAnswersReleased = currentSession.answersReleased !== false && !answersLocked;

  useEffect(() => {
    if (!isScoreReleased) return;
    let active = true;
    fetchMyWeakTopics(4)
      .then((items) => {
        if (active && Array.isArray(items)) {
          setWeakTopics(items.filter((t) => t && typeof t.topic_name === 'string'));
        }
      })
      .catch(() => {
        if (active) setWeakTopics([]);
      });
    return () => {
      active = false;
    };
  }, [isScoreReleased, currentSession.id]);

  useEffect(() => {
    let isMounted = true;
    if (currentSession.scoreReleased === false) {
      return () => {
        isMounted = false;
      };
    }

    if (currentSession.answersReleased === false) {
      Promise.all([
        Promise.all(questionIds.map((id) => fetchSessionQuestion(currentSession.id, id))),
        fetchSessionAnswers(currentSession.id)
      ])
        .then(([qsRes, serverAnswers]) => {
          if (!isMounted) return;
          setAnswerKeys([]);
          setAnswersLocked(true);
          setLoadError(null);
          setQuestions(qsRes.filter((q): q is StudentQuestionContent => q !== null));
          setStudentAnswers(serverAnswers || getLocalSessionAnswers(currentSession.id));
        })
        .catch((err: unknown) => {
          if (!isMounted) return;
          setLoadError(getErrorMessage(err, 'Không thể tải danh sách câu hỏi bài thi.'));
        })
        .finally(() => {
          if (isMounted) setLoading(false);
        });
      return () => {
        isMounted = false;
      };
    }

    Promise.all([
      fetchSessionAnswerKeys(currentSession.id).catch((err: unknown) => {
        if (err instanceof ApiError && (err.status === 403 || err.code === 'RESULT_NOT_RELEASED')) {
          if (isMounted) setAnswersLocked(true);
          return { sessionId: currentSession.id, examId: currentSession.examId, questions: [] };
        }
        throw err;
      }),
      Promise.all(questionIds.map((id) => fetchSessionQuestion(currentSession.id, id))),
      fetchSessionAnswers(currentSession.id)
    ])
      .then(([keysRes, qsRes, serverAnswers]) => {
        if (!isMounted) return;
        setLoadError(null);
        setAnswerKeys(keysRes.questions || []);
        setQuestions(qsRes.filter((q): q is StudentQuestionContent => q !== null));
        setStudentAnswers(serverAnswers || getLocalSessionAnswers(currentSession.id));
      })
      .catch((err: unknown) => {
        if (!isMounted) return;
        setLoadError(getErrorMessage(err, 'Không thể tải dữ liệu bảng điểm chi tiết.'));
      })
      .finally(() => {
        if (isMounted) setLoading(false);
      });

    return () => {
      isMounted = false;
    };
  }, [
    currentSession.id,
    currentSession.examId,
    currentSession.scoreReleased,
    currentSession.answersReleased,
    questionIds
  ]);

  const handleRefreshResult = useCallback(async () => {
    setRefreshingResult(true);
    setRefreshError(null);
    try {
      const updated = await fetchStudentSession(currentSession.id);
      if (updated.scoreReleased !== false) {
        setLoading(true);
      }
      setRefreshedSession(updated);
      setAnswersLocked(updated.answersReleased === false);
    } catch (err: unknown) {
      setRefreshError(getErrorMessage(err, 'Không thể kiểm tra trạng thái kết quả'));
    } finally {
      setRefreshingResult(false);
    }
  }, [currentSession.id]);

  const handleRequestAi = useCallback(
    async (q: StudentQuestionContent, mode: AiTutorMode = 'EXPLAIN') => {
      const cacheKey = `${q.id}:${mode}`;
      setActiveAiMode((prev) => ({ ...prev, [q.id]: mode }));
      if (aiExplanations[cacheKey]?.text && !aiExplanations[cacheKey]?.loading) {
        return;
      }
      setAiExplanations((prev) => ({ ...prev, [cacheKey]: { text: '', loading: true } }));

      const userAns = studentAnswers[q.id];
      const selectedOptionId =
        q.questionType === 'SINGLE_CHOICE' ? userAns?.selectedOptionId : undefined;
      const studentAnswerSummary = buildStudentAnswerSummary(q, userAns);

      try {
        const res = await requestAiExplanation({
          questionId: q.id,
          selectedOptionId,
          mode,
          studentAnswerSummary
        });
        setAiExplanations((prev) => ({
          ...prev,
          [cacheKey]: { text: res.explanation, loading: false }
        }));
      } catch (err: unknown) {
        setAiExplanations((prev) => ({
          ...prev,
          [cacheKey]: {
            text: getErrorMessage(err, 'Không thể tải giải thích AI vào thời điểm này.'),
            loading: false
          }
        }));
      }
    },
    [aiExplanations, studentAnswers]
  );

  return {
    currentSession,
    questionIds,
    isScoreReleased,
    isAnswersReleased,
    refreshingResult,
    refreshError,
    answerKeys,
    questions,
    studentAnswers,
    loading,
    loadError,
    aiExplanations,
    activeAiMode,
    weakTopics,
    handleRefreshResult,
    handleRequestAi
  };
}
