import React from 'react';
import type {
  QuestionAnswerKeyItem,
  StudentQuestionContent
} from '../../../types/student-cbt';
import { MathView } from '../../../components/MathView';
import type { DrillSelectionState } from '../scorecardUtils';

export interface ScorecardRedoDrillBoxProps {
  question: StudentQuestionContent;
  keyInfo?: QuestionAnswerKeyItem;
  isDrillHidden: boolean;
  isDrillMode: boolean;
  drillState?: DrillSelectionState;
  onUpdateDrill: (next: DrillSelectionState) => void;
}

export const ScorecardRedoDrillBox: React.FC<ScorecardRedoDrillBoxProps> = ({
  question,
  keyInfo,
  isDrillHidden,
  isDrillMode,
  drillState,
  onUpdateDrill
}) => {
  return (
    <>
      {isDrillHidden &&
        (question.questionType === 'SINGLE_CHOICE' || question.questionType === 'SHORT_ANSWER') && (
          <div className="p-4 rounded-xl bg-emerald-50/70 border border-emerald-300 space-y-3 text-xs">
            <div className="font-bold text-emerald-900 flex items-center gap-1.5">
              <span className="material-symbols-outlined text-[17px]">replay</span>
              <span>Chế độ Làm lại câu sai — Tự thử sức trước khi xem đáp án</span>
            </div>
            {question.questionType === 'SINGLE_CHOICE' && question.options && (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                {question.options.map((opt) => (
                  <button
                    key={opt.id}
                    type="button"
                    onClick={() => onUpdateDrill({ ...drillState, optionId: opt.id })}
                    className={`p-2.5 rounded-lg border text-left flex items-center gap-2 transition-colors ${
                      drillState?.optionId === opt.id
                        ? 'bg-emerald-600 text-white border-emerald-700 font-bold'
                        : 'bg-white text-on-surface border-outline-variant/40 hover:border-emerald-500'
                    }`}
                  >
                    <span className="font-bold">{opt.optionLabel}.</span>
                    <MathView content={opt.optionText} />
                  </button>
                ))}
              </div>
            )}
            {question.questionType === 'SHORT_ANSWER' && (
              <input
                type="text"
                value={drillState?.text || ''}
                onChange={(e) => onUpdateDrill({ ...drillState, text: e.target.value })}
                placeholder="Nhập lại đáp án của bạn..."
                className="w-full sm:w-64 px-3 py-2 rounded-lg border border-emerald-300 bg-white text-on-surface font-mono"
              />
            )}
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => {
                  const isRight =
                    question.questionType === 'SINGLE_CHOICE'
                      ? Boolean(
                          drillState?.optionId &&
                            keyInfo?.correctOptionIds?.includes(drillState.optionId)
                        )
                      : Boolean(
                          drillState?.text &&
                            keyInfo?.correctShortAnswer &&
                            drillState.text.trim().toLowerCase() ===
                              keyInfo.correctShortAnswer.trim().toLowerCase()
                        );
                  onUpdateDrill({ ...drillState, checked: true, correct: isRight });
                }}
                className="px-3.5 py-1.5 rounded-lg bg-emerald-700 hover:bg-emerald-800 text-white font-bold"
              >
                Kiểm tra lại
              </button>
            </div>
          </div>
        )}

      {isDrillMode && drillState?.checked && (
        <div
          className={`p-3 rounded-xl border text-xs font-bold flex items-center justify-between ${
            drillState.correct
              ? 'bg-emerald-50 border-emerald-300 text-emerald-800'
              : 'bg-rose-50 border-rose-300 text-rose-800'
          }`}
        >
          <span>
            {drillState.correct
              ? 'Chính xác! Bạn đã sửa đúng câu này.'
              : 'Chưa đúng — hãy xem đáp án và thử hỏi "Bẫy & Mẹo nhanh" từ AI bên trên.'}
          </span>
          <button
            type="button"
            onClick={() => onUpdateDrill({ checked: false })}
            className="underline font-semibold ml-3"
          >
            Thử lại
          </button>
        </div>
      )}
    </>
  );
};
