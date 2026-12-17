import React from 'react';
import type { AiTutorMode } from '../../../types/student-cbt';
import { MathView } from '../../../components/MathView';
import type { AiExplanationState } from '../scorecardUtils';

export interface ScorecardAiTutorButtonsProps {
  questionId: number;
  currentMode: AiTutorMode;
  aiExplanations: Record<string, AiExplanationState>;
  onRequestAi: (mode: AiTutorMode) => void;
}

export const ScorecardAiTutorButtons: React.FC<ScorecardAiTutorButtonsProps> = ({
  questionId,
  currentMode,
  aiExplanations,
  onRequestAi
}) => {
  const explainState = aiExplanations[`${questionId}:EXPLAIN`];
  const hintState = aiExplanations[`${questionId}:HINT`];
  const trapState = aiExplanations[`${questionId}:TRAP_ANALYSIS`];

  return (
    <>
      <button
        type="button"
        onClick={() => onRequestAi('EXPLAIN')}
        disabled={explainState?.loading}
        className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-colors flex items-center gap-1.5 disabled:opacity-50 ${
          currentMode === 'EXPLAIN' && explainState
            ? 'bg-primary text-on-primary'
            : 'bg-primary/10 hover:bg-primary/20 text-primary'
        }`}
      >
        <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
          auto_stories
        </span>
        <span>{explainState?.loading ? 'Đang giải thích...' : 'Giải thích bằng AI'}</span>
      </button>
      <button
        type="button"
        onClick={() => onRequestAi('HINT')}
        disabled={hintState?.loading}
        className={`px-2.5 py-1.5 rounded-lg text-xs font-semibold transition-colors disabled:opacity-50 ${
          currentMode === 'HINT' && hintState
            ? 'bg-amber-600 text-white'
            : 'bg-amber-50 hover:bg-amber-100 text-amber-800'
        }`}
      >
        {hintState?.loading ? 'Đang gợi ý...' : 'Gợi ý Socratic'}
      </button>
      <button
        type="button"
        onClick={() => onRequestAi('TRAP_ANALYSIS')}
        disabled={trapState?.loading}
        className={`px-2.5 py-1.5 rounded-lg text-xs font-semibold transition-colors disabled:opacity-50 ${
          currentMode === 'TRAP_ANALYSIS' && trapState
            ? 'bg-violet-600 text-white'
            : 'bg-violet-50 hover:bg-violet-100 text-violet-800'
        }`}
      >
        {trapState?.loading ? 'Đang phân tích...' : 'Bẫy & Mẹo nhanh'}
      </button>
    </>
  );
};

export interface ScorecardAiTutorResponseProps {
  isAnswersReleased: boolean;
  isDrillHidden: boolean;
  officialExplanation?: string;
  currentMode: AiTutorMode;
  aiState?: AiExplanationState;
}

export const ScorecardAiTutorResponse: React.FC<ScorecardAiTutorResponseProps> = ({
  isAnswersReleased,
  isDrillHidden,
  officialExplanation,
  currentMode,
  aiState
}) => {
  return (
    <>
      {isAnswersReleased && !isDrillHidden && officialExplanation && (
        <div className="p-4 rounded-xl bg-surface-container-low border-l-4 border-primary space-y-1.5 text-xs text-on-surface leading-relaxed">
          <div className="font-bold text-primary flex items-center gap-1.5">
            <span className="material-symbols-outlined text-[16px]">menu_book</span>
            <span>Lời giải chi tiết:</span>
          </div>
          <div className="whitespace-pre-line">
            <MathView content={officialExplanation} />
          </div>
        </div>
      )}

      {aiState && (
        <div className="p-4 rounded-xl bg-surface-container-low border border-primary/30 space-y-2 text-xs">
          <div className="font-bold text-primary flex items-center gap-1.5">
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
              auto_stories
            </span>
            <span>
              {currentMode === 'HINT'
                ? 'Gia sư AI — Gợi ý Socratic từng bước:'
                : currentMode === 'TRAP_ANALYSIS'
                  ? 'Gia sư AI — Phân tích bẫy & Mẹo giải nhanh:'
                  : 'Giải thích chi tiết & phân tích lời giải:'}
            </span>
          </div>
          {aiState.loading ? (
            <div className="flex items-center gap-2 text-outline py-2">
              <span className="material-symbols-outlined text-[16px] animate-spin text-primary">
                sync
              </span>
              <span>AI đang phân tích các phương án và tổng hợp phương pháp giải...</span>
            </div>
          ) : (
            <div className="text-on-surface whitespace-pre-line leading-relaxed">
              <MathView content={aiState.text} />
            </div>
          )}
        </div>
      )}
    </>
  );
};
