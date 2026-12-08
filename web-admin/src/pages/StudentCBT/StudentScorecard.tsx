import React, { useEffect, useState, useMemo } from 'react';
import type {
  StudentSessionInfo,
  StudentQuestionContent,
  QuestionAnswerKeyItem,
  SubmitAnswerPayload
} from '../../types/student-cbt';
import {
  fetchSessionAnswerKeys,
  fetchSessionQuestion,
  fetchStudentSession,
  requestAiExplanation,
  createStudentTicket,
  getLocalSessionAnswers,
  fetchSessionAnswers
} from '../../services/api';
import { MathView } from '../../components/MathView';
import { AdmissionPredictorWidget } from './AdmissionPredictorWidget';

interface StudentScorecardProps {
  session: StudentSessionInfo;
  examTitle: string;
  onReturnToLobby: () => void;
}

export const StudentScorecard: React.FC<StudentScorecardProps> = ({
  session,
  examTitle,
  onReturnToLobby
}) => {
  const [refreshedSession, setRefreshedSession] = useState<StudentSessionInfo | null>(null);
  const currentSession = refreshedSession && refreshedSession.id === session.id ? refreshedSession : session;
  const [refreshingResult, setRefreshingResult] = useState<boolean>(false);
  const [refreshError, setRefreshError] = useState<string | null>(null);
  const [answerKeys, setAnswerKeys] = useState<QuestionAnswerKeyItem[]>([]);
  const [answersLocked, setAnswersLocked] = useState<boolean>(currentSession.answersReleased === false);
  const [questions, setQuestions] = useState<StudentQuestionContent[]>([]);
  const [studentAnswers, setStudentAnswers] = useState<Record<number, SubmitAnswerPayload>>(() => getLocalSessionAnswers(session.id));
  const [loading, setLoading] = useState<boolean>(() => currentSession.scoreReleased !== false);

  // AI explanation state: questionId -> { text, loading }
  const [aiExplanations, setAiExplanations] = useState<Record<number, { text: string; loading: boolean }>>({});

  // Ticket modal state
  const [ticketModal, setTicketModal] = useState<{ isOpen: boolean; questionId: number | null; code?: string }>({
    isOpen: false,
    questionId: null
  });
  const [ticketMessage, setTicketMessage] = useState<string>('');
  const [ticketSending, setTicketSending] = useState<boolean>(false);
  const [ticketSuccess, setTicketSuccess] = useState<string | null>(null);
  const [ticketError, setTicketError] = useState<string | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);

  const questionIds = useMemo(() => (
    currentSession.orderedQuestionIds && currentSession.orderedQuestionIds.length > 0
      ? currentSession.orderedQuestionIds
      : []
  ), [currentSession.orderedQuestionIds]);

  const isScoreReleased = currentSession.scoreReleased !== false;
  const isAnswersReleased = currentSession.answersReleased !== false && !answersLocked;

  useEffect(() => {
    let isMounted = true;

    if (currentSession.scoreReleased === false) {
      return () => {
        isMounted = false;
      };
    }

    if (currentSession.answersReleased === false) {
      Promise.all([
        Promise.all(questionIds.map(id => fetchSessionQuestion(currentSession.id, id))),
        fetchSessionAnswers(currentSession.id)
      ])
        .then(([qsRes, serverAnswers]) => {
          if (!isMounted) return;
          setAnswerKeys([]);
          setAnswersLocked(true);
          setLoadError(null);
          const validQs = qsRes.filter((q): q is StudentQuestionContent => q !== null);
          setQuestions(validQs);
          setStudentAnswers(serverAnswers || getLocalSessionAnswers(currentSession.id));
        })
        .catch((err: unknown) => {
          if (!isMounted) return;
          setLoadError(err instanceof Error ? err.message : 'Không thể tải danh sách câu hỏi bài thi.');
        })
        .finally(() => {
          if (isMounted) setLoading(false);
        });
      return () => {
        isMounted = false;
      };
    }

    Promise.all([
      fetchSessionAnswerKeys(currentSession.id).catch((err: any) => {
        if (err?.status === 403 || err?.code === 'RESULT_NOT_RELEASED') {
          if (isMounted) setAnswersLocked(true);
          return { sessionId: currentSession.id, examId: currentSession.examId, questions: [] };
        }
        throw err;
      }),
      Promise.all(questionIds.map(id => fetchSessionQuestion(currentSession.id, id))),
      fetchSessionAnswers(currentSession.id)
    ])
      .then(([keysRes, qsRes, serverAnswers]) => {
        if (!isMounted) return;
        setLoadError(null);
        setAnswerKeys(keysRes.questions || []);
        const validQs = qsRes.filter((q): q is StudentQuestionContent => q !== null);
        setQuestions(validQs);
        if (serverAnswers) {
          setStudentAnswers(serverAnswers);
        } else {
          setStudentAnswers(getLocalSessionAnswers(currentSession.id));
        }
      })
      .catch((err: unknown) => {
        if (!isMounted) return;
        setLoadError(err instanceof Error ? err.message : 'Không thể tải dữ liệu bảng điểm chi tiết.');
      })
      .finally(() => {
        if (isMounted) setLoading(false);
      });

    return () => {
      isMounted = false;
    };
  }, [currentSession.id, currentSession.examId, currentSession.scoreReleased, currentSession.answersReleased, questionIds]);

  const handleRefreshResult = async () => {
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
      setRefreshError(err instanceof Error ? err.message : 'Không thể kiểm tra trạng thái kết quả');
    } finally {
      setRefreshingResult(false);
    }
  };

  const handleRequestAi = async (questionId: number) => {
    setAiExplanations(prev => ({
      ...prev,
      [questionId]: { text: '', loading: true }
    }));

    try {
      const res = await requestAiExplanation({ questionId });
      setAiExplanations(prev => ({
        ...prev,
        [questionId]: { text: res.explanation, loading: false }
      }));
    } catch (err: unknown) {
      setAiExplanations(prev => ({
        ...prev,
        [questionId]: {
          text: err instanceof Error ? err.message : 'Không thể tải giải thích AI vào thời điểm này.',
          loading: false
        }
      }));
    }
  };

  const handleOpenTicketModal = (questionId: number, code: string) => {
    setTicketModal({ isOpen: true, questionId, code });
    setTicketMessage('');
    setTicketSuccess(null);
    setTicketError(null);
  };

  const handleSendTicket = async () => {
    if (!ticketMessage.trim() || !ticketModal.questionId) return;
    setTicketSending(true);
    setTicketError(null);
    try {
      await createStudentTicket({
        questionId: ticketModal.questionId,
        message: ticketMessage.trim()
      });
      setTicketSuccess('Đã gửi phản ánh thành công! Ban chuyên môn V-SAT sẽ kiểm tra và phản hồi.');
      setTimeout(() => {
        setTicketModal({ isOpen: false, questionId: null });
        setTicketSuccess(null);
      }, 1800);
    } catch (err: unknown) {
      setTicketError(err instanceof Error ? err.message : 'Gửi phản ánh thất bại, vui lòng thử lại.');
    } finally {
      setTicketSending(false);
    }
  };

  const formatSpentTime = (seconds?: number) => {
    if (!seconds) return '00:00';
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${m} phút ${s} giây`;
  };

  const scoreDisplay = currentSession.score !== undefined && currentSession.score !== null ? Number(currentSession.score).toFixed(2) : '--';
  const rawScoreDisplay = currentSession.rawScore !== undefined && currentSession.rawScore !== null ? Number(currentSession.rawScore).toFixed(1) : '--';
  const maxRawScoreDisplay = currentSession.maxRawScore !== undefined && currentSession.maxRawScore !== null ? Number(currentSession.maxRawScore).toFixed(1) : '150.0';
  const percentDisplay = currentSession.scorePercentage !== undefined && currentSession.scorePercentage !== null ? Number(currentSession.scorePercentage).toFixed(1) : '--';
  const correctCount = currentSession.correctCount ?? 0;

  const estimated3SubjectScore = currentSession.rawScore !== undefined && currentSession.rawScore !== null
    ? Math.min(450, Math.round(currentSession.rawScore * 3 * 10) / 10)
    : (currentSession.score !== undefined && currentSession.score !== null ? Math.round((currentSession.score / 10) * 450) : 0);

  return (
    <div className="p-margin max-w-5xl mx-auto space-y-8 pb-16">
      {/* Top Banner Card: Exam Result Scorecard */}
      <div className="p-6 md:p-8 rounded-3xl bg-surface-container-lowest border border-outline-variant/30 shadow-md space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-outline-variant/20 pb-4">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-[11px] font-bold tracking-wider uppercase px-2.5 py-0.5 rounded-full bg-emerald-100 text-emerald-800">
                Hoàn thành bài thi
              </span>
              {currentSession.variantCode && (
                <span className="text-[11px] font-mono font-bold px-2.5 py-0.5 rounded-full bg-primary/10 text-primary">
                  Mã đề {currentSession.variantCode}
                </span>
              )}
            </div>
            <h1 className="font-headline-lg font-bold text-xl md:text-2xl text-on-surface mt-1">
              Bảng Điểm Kết Quả: {examTitle}
            </h1>
            <p className="text-xs text-outline mt-0.5">
              Mã phiên thi: #{currentSession.id} • Thời gian nộp bài: {currentSession.submittedAt ? new Date(currentSession.submittedAt).toLocaleTimeString('vi-VN') : 'Vừa xong'}
            </p>
          </div>

          <button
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
                  Bài thi đã nộp — Điểm & đáp án đang tạm khóa theo chính sách ca thi
                </h2>
                <p className="text-xs text-amber-900">
                  Chính sách áp dụng: <span className="font-mono font-bold">{currentSession.resultPolicy || 'RESTRICTED'}</span>.
                  {currentSession.resultAvailableAt
                    ? ` Dự kiến công bố sau: ${new Date(currentSession.resultAvailableAt).toLocaleString('vi-VN')}.`
                    : ' Kết quả sẽ hiển thị sau khi ca thi kết thúc hoặc quản trị viên công bố.'}
                </p>
                {refreshError && (
                  <p className="text-xs text-rose-700 font-semibold">{refreshError}</p>
                )}
              </div>
            </div>
            <div>
              <button
                type="button"
                onClick={handleRefreshResult}
                disabled={refreshingResult}
                className="px-4 py-2 rounded-xl bg-amber-700 hover:bg-amber-800 text-white text-xs font-bold flex items-center gap-1.5 disabled:opacity-50 transition-colors"
              >
                <span className={`material-symbols-outlined text-[16px] ${refreshingResult ? 'animate-spin' : ''}`}>refresh</span>
                <span>{refreshingResult ? 'Đang kiểm tra...' : 'Kiểm tra lại kết quả'}</span>
              </button>
            </div>
          </div>
        ) : (
        /* 4 Score Metrics */
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
          {/* Metric 1: V-SAT Scaled Score */}
          <div className="p-4 rounded-2xl bg-gradient-to-br from-primary/10 to-primary-container/20 border border-primary/20 space-y-1">
            <span className="text-xs text-outline font-semibold">Điểm quy chuẩn V-SAT</span>
            <div className="flex items-baseline gap-1">
              <span className="font-headline-lg text-3xl font-black text-primary">{scoreDisplay}</span>
              <span className="text-xs text-outline">/ 10</span>
            </div>
            <p className="text-[11px] text-on-surface-variant">Thang điểm chuẩn hóa tuyển sinh</p>
          </div>

          {/* Metric 2: Raw Score */}
          <div className="p-4 rounded-2xl bg-surface-container-low border border-outline-variant/30 space-y-1">
            <span className="text-xs text-outline font-semibold">Điểm thô đạt được</span>
            <div className="flex items-baseline gap-1">
              <span className="font-headline-lg text-2xl font-bold text-on-surface">{rawScoreDisplay}</span>
              <span className="text-xs text-outline">/ {maxRawScoreDisplay}</span>
            </div>
            <p className="text-[11px] text-on-surface-variant">Tổng điểm các câu hỏi đã làm</p>
          </div>

          {/* Metric 3: Correct Count & Percentage */}
          <div className="p-4 rounded-2xl bg-surface-container-low border border-outline-variant/30 space-y-1">
            <span className="text-xs text-outline font-semibold">Tỷ lệ chính xác</span>
            <div className="flex items-baseline gap-1">
              <span className="font-headline-lg text-2xl font-bold text-emerald-700">{percentDisplay}%</span>
              <span className="text-xs text-outline">({correctCount}/{questionIds.length})</span>
            </div>
            <p className="text-[11px] text-on-surface-variant">Số lượng câu trả lời đúng</p>
          </div>

          {/* Metric 4: Time spent */}
          <div className="p-4 rounded-2xl bg-surface-container-low border border-outline-variant/30 space-y-1">
            <span className="text-xs text-outline font-semibold">Thời gian làm bài</span>
            <div className="font-headline-lg text-xl font-bold text-on-surface">
              {formatSpentTime(currentSession.timeSpentSeconds)}
            </div>
            <p className="text-[11px] text-on-surface-variant">Tốc độ làm bài thực tế</p>
          </div>
        </div>
        )}
      </div>

      {/* P2: Admission Predictor Widget */}
      {isScoreReleased && (
      <AdmissionPredictorWidget
        initialScore={estimated3SubjectScore}
        title="Dự đoán Trúng tuyển Đại học từ Kết quả Bài thi"
        subtitle={`Điểm V-SAT vừa hoàn thành quy đổi 3 môn (${estimated3SubjectScore.toFixed(1)}/450). Hệ thống tự động phân loại xác suất trúng tuyển vào các trường HUB, UEL, CTU, UFM, HCMUS, SGU theo 3 mức An toàn, Phù hợp và Rủi ro.`}
      />
      )}

      {/* Detailed Review Section */}
      {isScoreReleased && (
      <div className="space-y-4">
        {!isAnswersReleased && (
          <div className="p-4 rounded-2xl bg-amber-50 border border-amber-200 text-amber-900 text-xs flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <span className="material-symbols-outlined text-amber-700 text-[20px]">visibility_off</span>
              <span>
                Đáp án chi tiết và lời giải tạm thời bị ẩn theo chính sách ca thi ({currentSession.resultPolicy || 'RESTRICTED'}).
              </span>
            </div>
            <button
              type="button"
              onClick={handleRefreshResult}
              disabled={refreshingResult}
              className="self-start sm:self-center px-3 py-1.5 rounded-lg bg-amber-700 hover:bg-amber-800 text-white font-bold disabled:opacity-50"
            >
              {refreshingResult ? 'Đang kiểm tra...' : 'Kiểm tra lại'}
            </button>
          </div>
        )}
        <div className="flex items-center justify-between border-b border-outline-variant/30 pb-3">
          <div>
            <h2 className="font-headline-sm font-bold text-lg text-on-surface flex items-center gap-2">
              <span className="material-symbols-outlined text-primary text-[22px]">fact_check</span>
              Rà Soát Câu Hỏi & Đáp Án Chi Tiết
            </h2>
            <p className="text-xs text-outline">
              Đối chiếu đáp án chính thức, xem phân tích học thuật và tham vấn giải thích chi tiết từ AI.
            </p>
          </div>
          <span className="text-xs font-semibold text-outline">
            {questions.length} câu hỏi
          </span>
        </div>

        {loading ? (
          <div className="p-12 text-center text-outline space-y-2">
            <span className="material-symbols-outlined text-3xl animate-spin text-primary">sync</span>
            <p className="text-sm">Đang tải đáp án và lời giải chi tiết...</p>
          </div>
        ) : (
          <div className="space-y-6">
            {questions.map((q, idx) => {
              const keyInfo = answerKeys.find(k => k.questionId === q.id);
              const aiState = aiExplanations[q.id];
              const userAns = studentAnswers[q.id];
              const isFirstAudioInGroup = q.questionGroup?.id
                ? questions.findIndex(item => item.questionGroup?.id === q.questionGroup?.id) === idx
                : false;

              return (
                <div
                  key={q.id}
                  className="p-6 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 hover:border-outline-variant/60 transition-all space-y-4 shadow-xs"
                >
                  {/* Question header */}
                  <div className="flex items-center justify-between border-b border-outline-variant/20 pb-3">
                    <div className="flex items-center gap-3">
                      <span className="px-3 py-1 rounded-lg bg-surface-container-high text-on-surface font-bold text-xs">
                        Câu {idx + 1}
                      </span>
                      <span className="text-xs font-mono text-outline">{q.questionCode}</span>
                      <span className="text-[11px] px-2 py-0.5 rounded bg-primary-container text-on-primary font-semibold">
                        {q.questionType === 'SINGLE_CHOICE'
                          ? 'Trắc nghiệm 4 lựa chọn'
                          : q.questionType === 'TRUE_FALSE'
                          ? 'Đúng / Sai 4 ý'
                          : q.questionType === 'MATCHING'
                          ? 'Ghép hợp (Cột A - B)'
                          : 'Trả lời ngắn'}
                      </span>
                    </div>

                    <div className="flex items-center gap-2">
                      <button
                        onClick={() => handleRequestAi(q.id)}
                        disabled={aiState?.loading}
                        className="px-3 py-1.5 rounded-lg bg-primary/10 hover:bg-primary/20 text-primary text-xs font-bold transition-colors flex items-center gap-1.5 disabled:opacity-50"
                      >
                        <span className="material-symbols-outlined text-[16px]">psychology</span>
                        <span>{aiState?.loading ? 'Đang hỏi AI...' : 'Giải thích bằng AI'}</span>
                      </button>

                      <button
                        onClick={() => handleOpenTicketModal(q.id, q.questionCode)}
                        className="p-1.5 rounded-lg text-outline hover:text-rose-600 hover:bg-rose-50 transition-colors"
                        title="Báo lỗi câu hỏi"
                      >
                        <span className="material-symbols-outlined text-[18px]">report_problem</span>
                      </button>
                    </div>
                  </div>

                  {/* Passage snippet if question group exists */}
                  {q.questionGroup && (
                    <div className="p-3.5 rounded-xl bg-surface-container-low border border-outline-variant/20 text-xs text-on-surface-variant space-y-2">
                      <div className="font-bold text-primary flex items-center gap-1">
                        <span className="material-symbols-outlined text-[16px]">menu_book</span>
                        <span>{q.questionGroup.title || 'Ngữ liệu chung'}</span>
                      </div>
                      {q.questionGroup.audioUrl && isFirstAudioInGroup && (
                        <div className="pt-1">
                          <audio
                            controls
                            preload="none"
                            src={q.questionGroup.audioUrl}
                            className="w-full h-9"
                          />
                        </div>
                      )}
                      <div className="line-clamp-3">
                        <MathView content={q.questionGroup.passageText || ''} />
                      </div>
                      {q.questionGroup.imageUrl && (
                        <img
                          src={q.questionGroup.imageUrl}
                          alt="Hình minh họa ngữ liệu"
                          className="max-h-48 rounded-lg border border-outline-variant/30 object-contain bg-white"
                        />
                      )}
                    </div>
                  )}

                  {!q.questionGroup && q.audioUrl && (
                    <div className="p-3 rounded-xl bg-surface-container-low border border-outline-variant/20">
                      <audio
                        controls
                        preload="none"
                        src={q.audioUrl}
                        className="w-full h-9"
                      />
                    </div>
                  )}

                  {/* Question content */}
                  <div className="text-sm md:text-base font-medium text-on-surface leading-relaxed space-y-3">
                    <MathView content={q.content} />
                    {q.imageUrl && (
                      <img
                        src={q.imageUrl}
                        alt="Hình minh họa câu hỏi"
                        className="max-h-64 rounded-lg border border-outline-variant/30 object-contain bg-white"
                      />
                    )}
                  </div>

                  {/* 1. SINGLE_CHOICE */}
                  {q.questionType === 'SINGLE_CHOICE' && q.options && (
                    <div className="space-y-2.5 pt-1">
                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                        {q.options.map(opt => {
                          const isCorrectKey = keyInfo?.correctOptionIds?.includes(opt.id);
                          const isSelectedByUser = userAns?.selectedOptionId === opt.id;

                          let boxClass = 'bg-surface-container-low border-outline-variant/30 text-on-surface';
                          let badgeClass = 'bg-surface-container-high text-outline';
                          if (isCorrectKey) {
                            boxClass = 'bg-emerald-50 border-emerald-400 text-emerald-950 font-medium';
                            badgeClass = 'bg-emerald-600 text-white';
                          } else if (isSelectedByUser) {
                            boxClass = 'bg-rose-50 border-rose-400 text-rose-950 font-medium';
                            badgeClass = 'bg-rose-600 text-white';
                          }

                          return (
                            <div
                              key={opt.id}
                              className={`p-3 rounded-xl border flex items-start justify-between gap-2.5 text-xs ${boxClass}`}
                            >
                              <div className="flex items-start gap-2.5">
                                <span
                                  className={`w-6 h-6 rounded-md font-bold flex items-center justify-center flex-shrink-0 ${badgeClass}`}
                                >
                                  {opt.optionLabel}
                                </span>
                                <div className="pt-0.5 leading-relaxed space-y-1.5">
                                  <MathView content={opt.optionText} />
                                  {opt.imageUrl && (
                                    <img
                                      src={opt.imageUrl}
                                      alt={`Hình phương án ${opt.optionLabel}`}
                                      className="max-h-32 rounded border border-outline-variant/30 object-contain bg-white"
                                    />
                                  )}
                                </div>
                              </div>
                              <div className="flex flex-col items-end gap-1 flex-shrink-0">
                                {isSelectedByUser && (
                                  <span className={`px-2 py-0.5 rounded text-[10px] font-bold ${
                                    isCorrectKey ? 'bg-emerald-200 text-emerald-900' : 'bg-rose-200 text-rose-900'
                                  }`}>
                                    Bạn chọn
                                  </span>
                                )}
                                {isCorrectKey && (
                                  <span className="px-2 py-0.5 rounded text-[10px] font-bold bg-emerald-100 text-emerald-800">
                                    Đáp án đúng
                                  </span>
                                )}
                              </div>
                            </div>
                          );
                        })}
                      </div>
                      <div className="flex flex-wrap items-center gap-3 text-xs text-outline px-1">
                        <span>
                          Bạn chọn:{' '}
                          <strong className="text-on-surface">
                            {q.options.find(o => o.id === userAns?.selectedOptionId)?.optionLabel || 'Chưa chọn'}
                          </strong>
                        </span>
                        <span>•</span>
                        <span>
                          Đáp án đúng:{' '}
                          <strong className="text-emerald-700">
                            {q.options
                              .filter(o => keyInfo?.correctOptionIds?.includes(o.id))
                              .map(o => o.optionLabel)
                              .join(', ') || 'Chưa có key'}
                          </strong>
                        </span>
                      </div>
                    </div>
                  )}

                  {/* 2. TRUE_FALSE */}
                  {q.questionType === 'TRUE_FALSE' && (
                    <div className="divide-y divide-outline-variant/20 border border-outline-variant/30 rounded-xl overflow-hidden bg-surface-container-low text-xs">
                      {(q.trueFalseItems || [
                        { key: 'a', text: 'Mệnh đề a' },
                        { key: 'b', text: 'Mệnh đề b' },
                        { key: 'c', text: 'Mệnh đề c' },
                        { key: 'd', text: 'Mệnh đề d' }
                      ]).map(item => {
                        const userVal = (userAns?.answerPayload as Record<string, boolean> | undefined)?.[item.key];
                        const correctVal = keyInfo?.correctTrueFalse?.[item.key];
                        const isMatch = userVal !== undefined && correctVal !== undefined && userVal === correctVal;

                        return (
                          <div key={item.key} className="p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                            <div className="flex items-start gap-2 flex-1">
                              <span className="font-bold text-outline">({item.key})</span>
                              <MathView content={item.text} />
                            </div>
                            <div className="flex flex-wrap items-center gap-2 self-end sm:self-center flex-shrink-0">
                              <span
                                className={`px-2 py-0.5 rounded text-[11px] font-semibold ${
                                  userVal === undefined
                                    ? 'bg-surface-container-high text-outline'
                                    : isMatch
                                    ? 'bg-emerald-100 text-emerald-800'
                                    : 'bg-rose-100 text-rose-800'
                                }`}
                              >
                                Bạn chọn: {userVal === true ? 'Đúng' : userVal === false ? 'Sai' : 'Chưa chọn'}
                              </span>
                              <span
                                className={`px-2 py-0.5 rounded text-[11px] font-bold ${
                                  correctVal === true
                                    ? 'bg-emerald-600 text-white'
                                    : correctVal === false
                                    ? 'bg-rose-600 text-white'
                                    : 'bg-surface-container-high text-outline'
                                }`}
                              >
                                Đáp án đúng: {correctVal === true ? 'ĐÚNG' : correctVal === false ? 'SAI' : 'CHƯA CÓ KEY'}
                              </span>
                            </div>
                          </div>
                        );
                      })}
                    </div>
                  )}

                  {/* 3. MATCHING */}
                  {q.questionType === 'MATCHING' && (
                    <div className="space-y-3 pt-1 text-xs">
                      {q.matchingChoices && q.matchingChoices.length > 0 && (
                        <div className="p-3 rounded-xl bg-surface-container-low border border-outline-variant/30 space-y-2">
                          <div className="font-bold text-primary uppercase tracking-wide text-[11px]">
                            Danh sách lựa chọn Cột B
                          </div>
                          <div className="grid grid-cols-1 sm:grid-cols-2 gap-1.5">
                            {q.matchingChoices.map(choice => (
                              <div key={choice.key} className="flex items-start gap-2">
                                <span className="px-1.5 py-0.5 rounded bg-surface-container-high font-bold text-on-surface">
                                  {choice.key}
                                </span>
                                <span className="leading-relaxed">
                                  <MathView content={choice.text} />
                                </span>
                              </div>
                            ))}
                          </div>
                        </div>
                      )}

                      <div className="divide-y divide-outline-variant/20 border border-outline-variant/30 rounded-xl overflow-hidden bg-surface-container-low">
                        {(q.options || []).map((opt, optIdx) => {
                          const premiseKey = opt.optionLabel || String(optIdx + 1);
                          const userMatching = (userAns?.answerPayload as Record<string, string> | undefined) || {};
                          const userChoice = userMatching[premiseKey];
                          const correctChoice = keyInfo?.correctMatching?.[premiseKey];
                          const isMatch = Boolean(userChoice && correctChoice && userChoice === correctChoice);

                          return (
                            <div
                              key={opt.id || premiseKey}
                              className="p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2"
                            >
                              <div className="flex items-start gap-2 flex-1">
                                <span className="font-bold text-primary">({premiseKey})</span>
                                <MathView content={opt.optionText} />
                              </div>
                              <div className="flex flex-wrap items-center gap-2 self-end sm:self-center flex-shrink-0">
                                <span
                                  className={`px-2 py-0.5 rounded font-semibold ${
                                    !userChoice
                                      ? 'bg-surface-container-high text-outline'
                                      : isMatch
                                      ? 'bg-emerald-100 text-emerald-800'
                                      : 'bg-rose-100 text-rose-800'
                                  }`}
                                >
                                  Bạn chọn: {userChoice || 'Chưa chọn'}
                                </span>
                                <span className="px-2 py-0.5 rounded font-bold bg-emerald-600 text-white">
                                  Đáp án đúng: {correctChoice || 'Chưa có key'}
                                </span>
                              </div>
                            </div>
                          );
                        })}
                      </div>
                    </div>
                  )}

                  {/* 4. SHORT_ANSWER */}
                  {q.questionType === 'SHORT_ANSWER' && (() => {
                    const rawVal = userAns?.answerPayload?.value;
                    const userShort = typeof rawVal === 'string' ? rawVal.trim() : '';
                    const correctShort = keyInfo?.correctShortAnswer || '';
                    const isShortMatch = Boolean(
                      userShort && correctShort && userShort.toLowerCase() === correctShort.trim().toLowerCase()
                    );

                    return (
                      <div className="p-3.5 rounded-xl bg-surface-container-low border border-outline-variant/20 flex flex-wrap items-center gap-4 text-xs">
                        <div className="flex items-center gap-2">
                          <span className="text-outline font-semibold">Bạn trả lời:</span>
                          <span
                            className={`font-mono font-bold text-sm px-2.5 py-0.5 rounded ${
                              !userShort
                                ? 'bg-surface-container-high text-outline'
                                : isShortMatch
                                ? 'bg-emerald-100 text-emerald-800'
                                : 'bg-rose-100 text-rose-800'
                            }`}
                          >
                            {userShort || 'Chưa trả lời'}
                          </span>
                        </div>
                        <div className="flex items-center gap-2">
                          <span className="text-outline font-semibold">Đáp án đúng:</span>
                          <span className="font-mono font-bold text-sm text-emerald-800 px-2.5 py-0.5 rounded bg-emerald-100">
                            {correctShort || 'Chưa có key'}
                          </span>
                        </div>
                      </div>
                    );
                  })()}

                  {/* Detailed explanation */}
                  {keyInfo?.explanation && (
                    <div className="p-4 rounded-xl bg-surface-container-low border-l-4 border-primary space-y-1.5 text-xs text-on-surface leading-relaxed">
                      <div className="font-bold text-primary flex items-center gap-1.5">
                        <span className="material-symbols-outlined text-[16px]">menu_book</span>
                        <span>Lời giải chi tiết:</span>
                      </div>
                      <div className="whitespace-pre-line">
                        <MathView content={keyInfo.explanation} />
                      </div>
                    </div>
                  )}

                  {/* AI Explanation Card (when requested) */}
                  {aiState && (
                    <div className="p-4 rounded-xl bg-gradient-to-r from-primary/5 via-primary-container/10 to-transparent border border-primary/30 space-y-2 text-xs">
                      <div className="font-bold text-primary flex items-center gap-1.5">
                        <span className="material-symbols-outlined text-[18px]">psychology</span>
                        <span>Phân tích thông minh từ Trợ lý AI V-SAT:</span>
                      </div>
                      {aiState.loading ? (
                        <div className="flex items-center gap-2 text-outline py-2">
                          <span className="material-symbols-outlined text-[16px] animate-spin text-primary">sync</span>
                          <span>AI đang phân tích các phương án và tổng hợp phương pháp giải...</span>
                        </div>
                      ) : (
                        <div className="text-on-surface whitespace-pre-line leading-relaxed">
                          <MathView content={aiState.text} />
                        </div>
                      )}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>
      )}

      {/* Ticket Modal */}
      {ticketModal.isOpen && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-surface-container-lowest rounded-2xl p-6 max-w-md w-full border border-outline-variant/40 shadow-xl space-y-4">
            <div className="flex items-center justify-between border-b border-outline-variant/20 pb-3">
              <div className="flex items-center gap-2">
                <span className="material-symbols-outlined text-rose-600 text-[20px]">report_problem</span>
                <h3 className="font-headline-sm font-bold text-sm text-on-surface">
                  Báo lỗi câu hỏi {ticketModal.code ? `(${ticketModal.code})` : ''}
                </h3>
              </div>
              <button
                onClick={() => setTicketModal({ isOpen: false, questionId: null })}
                className="text-outline hover:text-on-surface"
              >
                <span className="material-symbols-outlined text-[18px]">close</span>
              </button>
            </div>

            {ticketSuccess ? (
              <div className="p-4 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-medium text-center space-y-2">
                <span className="material-symbols-outlined text-2xl text-emerald-600 block">check_circle</span>
                <p>{ticketSuccess}</p>
              </div>
            ) : (
              <div className="space-y-3">
                <p className="text-xs text-on-surface-variant">
                  Vui lòng mô tả chi tiết vấn đề bạn gặp phải (sai đề bài, sai key đáp án, lỗi công thức hiển thị...):
                </p>
                <textarea
                  value={ticketMessage}
                  onChange={(e) => setTicketMessage(e.target.value)}
                  rows={4}
                  placeholder="Nhập nội dung phản ánh tại đây..."
                  className="w-full p-3 rounded-xl border border-outline-variant/40 bg-surface text-on-surface text-xs focus:border-primary focus:ring-1 focus:ring-primary outline-none resize-none"
                />

                {ticketError && (
                  <p className="text-xs text-rose-600 font-semibold">{ticketError}</p>
                )}

                <div className="flex items-center justify-end gap-2 pt-2">
                  <button
                    onClick={() => setTicketModal({ isOpen: false, questionId: null })}
                    className="px-3 py-1.5 rounded-lg text-xs font-semibold text-outline hover:bg-surface-container-high transition-colors"
                  >
                    Hủy
                  </button>
                  <button
                    onClick={handleSendTicket}
                    disabled={ticketSending || !ticketMessage.trim()}
                    className="px-4 py-1.5 rounded-lg bg-primary text-on-primary text-xs font-bold hover:bg-primary/90 transition-colors disabled:opacity-50 flex items-center gap-1.5"
                  >
                    {ticketSending ? (
                      <>
                        <span className="material-symbols-outlined text-[15px] animate-spin">sync</span>
                        <span>Đang gửi...</span>
                      </>
                    ) : (
                      <>
                        <span className="material-symbols-outlined text-[15px]">send</span>
                        <span>Gửi phản ánh</span>
                      </>
                    )}
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
