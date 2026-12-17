import React, { useMemo, useState } from 'react';
import type { StudentSessionInfo } from '../../types/student-cbt';
import { formatResultPolicyVi } from '../../utils/cbt';
import { AdmissionPredictorWidget } from './AdmissionPredictorWidget';
import {
  estimateThreeSubjectScore,
  isQuestionWrong,
  type DrillSelectionState
} from './scorecardUtils';
import { useScorecardData } from './hooks/useScorecardData';
import { ScorecardSummaryBanner } from './components/ScorecardSummaryBanner';
import { WeakTopicsPanel } from './components/WeakTopicsPanel';
import { ScorecardQuestionCard } from './components/ScorecardQuestionCard';
import { ReportQuestionTicketModal } from './components/ReportQuestionTicketModal';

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
  const {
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
  } = useScorecardData(session);

  const [reviewFilter, setReviewFilter] = useState<'ALL' | 'WRONG' | 'DRILL'>('ALL');
  const [drillSelections, setDrillSelections] = useState<Record<number, DrillSelectionState>>({});
  const [ticketModal, setTicketModal] = useState<{
    isOpen: boolean;
    questionId: number | null;
    code?: string;
  }>({ isOpen: false, questionId: null });

  const wrongQuestions = useMemo(
    () =>
      questions.filter((q) =>
        isQuestionWrong(q, isAnswersReleased, answerKeys, studentAnswers)
      ),
    [questions, isAnswersReleased, answerKeys, studentAnswers]
  );

  const displayedQuestions = useMemo(
    () => (isAnswersReleased && reviewFilter !== 'ALL' ? wrongQuestions : questions),
    [isAnswersReleased, reviewFilter, wrongQuestions, questions]
  );

  const masteredDrillCount = useMemo(
    () =>
      wrongQuestions.filter(
        (q) => drillSelections[q.id]?.checked && drillSelections[q.id]?.correct
      ).length,
    [wrongQuestions, drillSelections]
  );

  const estimated3SubjectScore = estimateThreeSubjectScore(currentSession);

  return (
    <div className="p-margin max-w-5xl mx-auto space-y-8 pb-16">
      <ScorecardSummaryBanner
        session={currentSession}
        examTitle={examTitle}
        totalQuestionCount={questionIds.length}
        isScoreReleased={isScoreReleased}
        loadError={loadError}
        refreshingResult={refreshingResult}
        refreshError={refreshError}
        onRefreshResult={() => void handleRefreshResult()}
        onReturnToLobby={onReturnToLobby}
      />

      {isScoreReleased && (
        <AdmissionPredictorWidget
          initialScore={estimated3SubjectScore}
          title="Dự đoán Trúng tuyển Đại học từ Kết quả Bài thi"
          subtitle={`Ước lượng quy đổi 3 môn giả định đều nhau (${estimated3SubjectScore.toFixed(1)}/450 từ bài thi hiện tại) — bạn có thể chỉnh điểm thực tế 3 môn bên dưới để đối chiếu HUB, UEL, CTU, UFM, HCMUS, SGU.`}
        />
      )}

      {isScoreReleased && (
        <WeakTopicsPanel weakTopics={weakTopics} onReturnToLobby={onReturnToLobby} />
      )}

      {isScoreReleased && (
        <div className="space-y-4">
          {!isAnswersReleased && (
            <div className="p-4 rounded-2xl bg-amber-50 border border-amber-200 text-amber-900 text-xs flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <span className="material-symbols-outlined text-amber-700 text-[20px]">
                  visibility_off
                </span>
                <span>
                  Đáp án chi tiết và lời giải tạm thời bị ẩn theo chính sách ca thi (
                  {formatResultPolicyVi(currentSession.resultPolicy)}).
                </span>
              </div>
              <button
                type="button"
                onClick={() => void handleRefreshResult()}
                disabled={refreshingResult}
                className="self-start sm:self-center px-3 py-1.5 rounded-lg bg-amber-700 hover:bg-amber-800 text-white font-bold disabled:opacity-50"
              >
                {refreshingResult ? 'Đang kiểm tra...' : 'Kiểm tra lại'}
              </button>
            </div>
          )}

          <div className="flex flex-col md:flex-row md:items-center justify-between gap-3 border-b border-outline-variant/30 pb-3">
            <div>
              <h2 className="font-headline-sm font-bold text-lg text-on-surface flex items-center gap-2">
                <span className="material-symbols-outlined text-primary text-[22px]">
                  fact_check
                </span>
                Rà Soát Câu Hỏi &amp; Đáp Án Chi Tiết
              </h2>
              <p className="text-xs text-outline">
                Đối chiếu đáp án chính thức, xem phân tích học thuật và tham vấn gia sư AI 3 chế độ.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              {isAnswersReleased && !loading && questions.length > 0 ? (
                <>
                  <button
                    type="button"
                    onClick={() => setReviewFilter('ALL')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-colors ${
                      reviewFilter === 'ALL'
                        ? 'bg-primary text-on-primary'
                        : 'bg-surface-container-high text-on-surface hover:bg-surface-container-highest'
                    }`}
                  >
                    Tất cả ({questions.length})
                  </button>
                  <button
                    type="button"
                    onClick={() => setReviewFilter('WRONG')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-colors ${
                      reviewFilter === 'WRONG'
                        ? 'bg-rose-600 text-white'
                        : 'bg-rose-50 text-rose-700 hover:bg-rose-100'
                    }`}
                  >
                    Chỉ câu sai ({wrongQuestions.length})
                  </button>
                  <button
                    type="button"
                    onClick={() => setReviewFilter('DRILL')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-colors flex items-center gap-1 ${
                      reviewFilter === 'DRILL'
                        ? 'bg-emerald-600 text-white'
                        : 'bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[15px]">replay</span>
                    <span>
                      Làm lại câu sai ({masteredDrillCount}/{wrongQuestions.length})
                    </span>
                  </button>
                </>
              ) : (
                <span className="text-xs font-semibold text-outline">{questions.length} câu hỏi</span>
              )}
            </div>
          </div>

          {loading ? (
            <div className="p-12 text-center text-outline space-y-2">
              <span className="material-symbols-outlined text-3xl animate-spin text-primary">
                sync
              </span>
              <p className="text-sm">Đang tải đáp án và lời giải chi tiết...</p>
            </div>
          ) : displayedQuestions.length === 0 ? (
            <div className="p-8 rounded-2xl bg-emerald-50 border border-emerald-200 text-emerald-900 text-center space-y-2">
              <span className="material-symbols-outlined text-3xl text-emerald-600">verified</span>
              <p className="text-sm font-bold">
                Tuyệt vời! Không có câu sai nào trong bộ lọc hiện tại.
              </p>
            </div>
          ) : (
            <div className="space-y-6">
              {displayedQuestions.map((q) => {
                const idx = questions.findIndex((item) => item.id === q.id);
                const isFirstAudioInGroup = q.questionGroup?.id
                  ? questions.findIndex((item) => item.questionGroup?.id === q.questionGroup?.id) ===
                    idx
                  : false;

                return (
                  <ScorecardQuestionCard
                    key={q.id}
                    question={q}
                    questionIndex={idx}
                    keyInfo={answerKeys.find((k) => k.questionId === q.id)}
                    userAns={studentAnswers[q.id]}
                    isAnswersReleased={isAnswersReleased}
                    isFirstAudioInGroup={isFirstAudioInGroup}
                    reviewFilter={reviewFilter}
                    currentMode={activeAiMode[q.id] || 'EXPLAIN'}
                    aiExplanations={aiExplanations}
                    drillState={drillSelections[q.id]}
                    onRequestAi={(question, mode) => void handleRequestAi(question, mode)}
                    onUpdateDrill={(questionId, next) =>
                      setDrillSelections((prev) => ({ ...prev, [questionId]: next }))
                    }
                    onOpenTicket={(questionId, code) =>
                      setTicketModal({ isOpen: true, questionId, code })
                    }
                  />
                );
              })}
            </div>
          )}
        </div>
      )}

      <ReportQuestionTicketModal
        key={ticketModal.questionId ?? 'closed'}
        isOpen={ticketModal.isOpen}
        questionId={ticketModal.questionId}
        questionCode={ticketModal.code}
        onClose={() => setTicketModal({ isOpen: false, questionId: null })}
      />
    </div>
  );
};
