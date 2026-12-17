import React from 'react';
import type {
  AiTutorMode,
  QuestionAnswerKeyItem,
  StudentQuestionContent,
  SubmitAnswerPayload
} from '../../../types/student-cbt';
import { resolveMediaUrl } from '../../../services/api';
import { getQuestionTypeLabel } from '../../../utils/questionLabels';
import { MathView } from '../../../components/MathView';
import type { AiExplanationState, DrillSelectionState } from '../scorecardUtils';
import { ScorecardAnswerReview } from './ScorecardAnswerReview';
import { ScorecardAiTutorButtons, ScorecardAiTutorResponse } from './ScorecardAiTutorBox';

export interface ScorecardQuestionCardProps {
  question: StudentQuestionContent;
  questionIndex: number;
  keyInfo?: QuestionAnswerKeyItem;
  userAns?: SubmitAnswerPayload;
  isAnswersReleased: boolean;
  isFirstAudioInGroup: boolean;
  reviewFilter: 'ALL' | 'WRONG' | 'DRILL';
  currentMode: AiTutorMode;
  aiExplanations: Record<string, AiExplanationState>;
  drillState?: DrillSelectionState;
  onRequestAi: (question: StudentQuestionContent, mode: AiTutorMode) => void;
  onUpdateDrill: (questionId: number, next: DrillSelectionState) => void;
  onOpenTicket: (questionId: number, code: string) => void;
}

export const ScorecardQuestionCard: React.FC<ScorecardQuestionCardProps> = ({
  question,
  questionIndex,
  keyInfo,
  userAns,
  isAnswersReleased,
  isFirstAudioInGroup,
  reviewFilter,
  currentMode,
  aiExplanations,
  drillState,
  onRequestAi,
  onUpdateDrill,
  onOpenTicket
}) => {
  const aiState = aiExplanations[`${question.id}:${currentMode}`];
  const isDrillHidden = isAnswersReleased && reviewFilter === 'DRILL' && !drillState?.checked;

  return (
    <div className="p-6 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 hover:border-outline-variant/60 transition-all space-y-4 shadow-sm">
      {/* Question header */}
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-outline-variant/20 pb-3">
        <div className="flex items-center gap-3">
          <span className="px-3 py-1 rounded-lg bg-surface-container-high text-on-surface font-bold text-xs">
            Câu {questionIndex + 1}
          </span>
          <span className="text-xs font-mono text-outline">{question.questionCode}</span>
          <span className="text-[11px] px-2 py-0.5 rounded bg-primary-container text-on-primary font-semibold">
            {getQuestionTypeLabel(question.questionType)}
          </span>
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          {isAnswersReleased && (
            <ScorecardAiTutorButtons
              questionId={question.id}
              currentMode={currentMode}
              aiExplanations={aiExplanations}
              onRequestAi={(mode) => onRequestAi(question, mode)}
            />
          )}

          <button
            type="button"
            onClick={() => onOpenTicket(question.id, question.questionCode)}
            className="p-1.5 rounded-lg text-outline hover:text-rose-600 hover:bg-rose-50 transition-colors"
            title="Báo lỗi câu hỏi"
          >
            <span className="material-symbols-outlined text-[18px]">report_problem</span>
          </button>
        </div>
      </div>

      {/* Passage snippet if question group exists */}
      {question.questionGroup && (
        <div className="p-3.5 rounded-xl bg-surface-container-low border border-outline-variant/20 text-xs text-on-surface-variant space-y-2">
          <div className="font-bold text-primary flex items-center gap-1">
            <span className="material-symbols-outlined text-[16px]">menu_book</span>
            <span>{question.questionGroup.title || 'Ngữ liệu chung'}</span>
          </div>
          {question.questionGroup.audioUrl && isFirstAudioInGroup && (
            <div className="pt-1">
              <audio
                controls
                preload="none"
                src={
                  resolveMediaUrl(question.questionGroup.audioUrl) ||
                  question.questionGroup.audioUrl
                }
                className="w-full h-9"
              />
            </div>
          )}
          <div className="line-clamp-3">
            <MathView content={question.questionGroup.passageText || ''} />
          </div>
          {question.questionGroup.imageUrl && (
            <img
              src={
                resolveMediaUrl(question.questionGroup.imageUrl) || question.questionGroup.imageUrl
              }
              alt="Hình minh họa ngữ liệu"
              className="max-h-48 max-w-full rounded-lg border border-outline-variant/30 object-contain bg-white"
            />
          )}
        </div>
      )}

      {!question.questionGroup && question.audioUrl && (
        <div className="p-3 rounded-xl bg-surface-container-low border border-outline-variant/20">
          <audio
            controls
            preload="none"
            src={resolveMediaUrl(question.audioUrl) || question.audioUrl}
            className="w-full h-9"
          />
        </div>
      )}

      {/* Question content */}
      <div className="text-sm md:text-base font-medium text-on-surface leading-relaxed space-y-3">
        <MathView content={question.content} />
        {question.imageUrl && (
          <img
            src={resolveMediaUrl(question.imageUrl) || question.imageUrl}
            alt="Hình minh họa câu hỏi"
            className="max-h-64 max-w-full rounded-lg border border-outline-variant/30 object-contain bg-white"
          />
        )}
      </div>

      {/* Answer review & Redo Drill */}
      <ScorecardAnswerReview
        question={question}
        keyInfo={keyInfo}
        userAns={userAns}
        isAnswersReleased={isAnswersReleased}
        reviewFilter={reviewFilter}
        drillState={drillState}
        onUpdateDrill={(next) => onUpdateDrill(question.id, next)}
      />

      {/* Official Explanation & AI Tutor Card */}
      <ScorecardAiTutorResponse
        isAnswersReleased={isAnswersReleased}
        isDrillHidden={isDrillHidden}
        officialExplanation={keyInfo?.explanation}
        currentMode={currentMode}
        aiState={aiState}
      />
    </div>
  );
};
