import React from 'react';
import type {
  QuestionAnswerKeyItem,
  StudentQuestionContent,
  SubmitAnswerPayload
} from '../../../types/student-cbt';
import { resolveMediaUrl } from '../../../services/api';
import { MathView } from '../../../components/MathView';
import { getTrueFalseItems } from '../cbtWorkspaceTypes';
import type { DrillSelectionState } from '../scorecardUtils';
import { ScorecardRedoDrillBox } from './ScorecardRedoDrillBox';

export interface ScorecardAnswerReviewProps {
  question: StudentQuestionContent;
  keyInfo?: QuestionAnswerKeyItem;
  userAns?: SubmitAnswerPayload;
  isAnswersReleased: boolean;
  reviewFilter: 'ALL' | 'WRONG' | 'DRILL';
  drillState?: DrillSelectionState;
  onUpdateDrill: (next: DrillSelectionState) => void;
}

export const ScorecardAnswerReview: React.FC<ScorecardAnswerReviewProps> = ({
  question,
  keyInfo,
  userAns,
  isAnswersReleased,
  reviewFilter,
  drillState,
  onUpdateDrill
}) => {
  const isDrillHidden = isAnswersReleased && reviewFilter === 'DRILL' && !drillState?.checked;

  const renderSingleChoice = () => {
    if (!question.options || isDrillHidden) return null;
    return (
      <div className="space-y-2.5 pt-1">
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
          {question.options.map((opt) => {
            const isCorrectKey =
              isAnswersReleased && Boolean(keyInfo?.correctOptionIds?.includes(opt.id));
            const isSelectedByUser = userAns?.selectedOptionId === opt.id;

            let boxClass = 'bg-surface-container-low border-outline-variant/30 text-on-surface';
            let badgeClass = 'bg-surface-container-high text-outline';
            if (isCorrectKey) {
              boxClass = 'bg-emerald-50 border-emerald-400 text-emerald-950 font-medium';
              badgeClass = 'bg-emerald-600 text-white';
            } else if (isSelectedByUser && !isAnswersReleased) {
              boxClass = 'bg-primary/5 border-primary/30 text-on-surface font-medium';
              badgeClass = 'bg-primary text-on-primary';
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
                        src={resolveMediaUrl(opt.imageUrl) || opt.imageUrl}
                        alt={`Hình phương án ${opt.optionLabel}`}
                        className="max-h-32 max-w-full rounded border border-outline-variant/30 object-contain bg-white"
                      />
                    )}
                  </div>
                </div>
                <div className="flex flex-col items-end gap-1 flex-shrink-0">
                  {isSelectedByUser && (
                    <span
                      className={`px-2 py-0.5 rounded text-[10px] font-bold ${
                        !isAnswersReleased
                          ? 'bg-primary/15 text-primary'
                          : isCorrectKey
                            ? 'bg-emerald-200 text-emerald-900'
                            : 'bg-rose-200 text-rose-900'
                      }`}
                    >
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
              {question.options.find((o) => o.id === userAns?.selectedOptionId)?.optionLabel ||
                'Chưa chọn'}
            </strong>
          </span>
          <span>•</span>
          <span>
            Đáp án đúng:{' '}
            <strong className={isAnswersReleased ? 'text-emerald-700' : 'text-amber-700'}>
              {!isAnswersReleased
                ? 'Đáp án chưa được công bố'
                : question.options
                    .filter((o) => keyInfo?.correctOptionIds?.includes(o.id))
                    .map((o) => o.optionLabel)
                    .join(', ') || 'Chưa có key'}
            </strong>
          </span>
        </div>
      </div>
    );
  };

  const renderTrueFalse = () => {
    const tfItems = getTrueFalseItems(question);
    if (tfItems.length === 0) {
      return (
        <div className="p-3.5 rounded-xl bg-amber-50 border border-amber-200 text-amber-900 text-xs">
          Không có dữ liệu mệnh đề Đúng/Sai cho câu hỏi này từ máy chủ.
        </div>
      );
    }

    return (
      <div className="divide-y divide-outline-variant/20 border border-outline-variant/30 rounded-xl overflow-hidden bg-surface-container-low text-xs">
        {tfItems.map((item) => {
          const userVal = (userAns?.answerPayload as Record<string, boolean> | undefined)?.[
            item.key
          ];
          const correctVal = isAnswersReleased ? keyInfo?.correctTrueFalse?.[item.key] : undefined;
          const isMatch = userVal !== undefined && correctVal !== undefined && userVal === correctVal;

          return (
            <div
              key={item.key}
              className="p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2"
            >
              <div className="flex items-start gap-2 flex-1">
                <span className="font-bold text-outline">({item.key})</span>
                <MathView content={item.text} />
              </div>
              <div className="flex flex-wrap items-center gap-2 self-end sm:self-center flex-shrink-0">
                <span
                  className={`px-2 py-0.5 rounded text-[11px] font-semibold ${
                    userVal === undefined || !isAnswersReleased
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
                    !isAnswersReleased
                      ? 'bg-amber-100 text-amber-800'
                      : correctVal === true
                        ? 'bg-emerald-600 text-white'
                        : correctVal === false
                          ? 'bg-rose-600 text-white'
                          : 'bg-surface-container-high text-outline'
                  }`}
                >
                  Đáp án đúng:{' '}
                  {!isAnswersReleased
                    ? 'Đáp án chưa được công bố'
                    : correctVal === true
                      ? 'ĐÚNG'
                      : correctVal === false
                        ? 'SAI'
                        : 'Chưa có key'}
                </span>
              </div>
            </div>
          );
        })}
      </div>
    );
  };

  const renderMatching = () => (
    <div className="space-y-3 pt-1 text-xs">
      {question.matchingChoices && question.matchingChoices.length > 0 && (
        <div className="p-3 rounded-xl bg-surface-container-low border border-outline-variant/30 space-y-2">
          <div className="font-bold text-primary uppercase tracking-wide text-[11px]">
            Danh sách lựa chọn Cột B
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-1.5">
            {question.matchingChoices.map((choice) => (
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
        {(question.options || []).map((opt, optIdx) => {
          const premiseKey = opt.optionLabel || String(optIdx + 1);
          const userMatching = (userAns?.answerPayload as Record<string, string> | undefined) || {};
          const userChoice = userMatching[premiseKey];
          const correctChoice = isAnswersReleased ? keyInfo?.correctMatching?.[premiseKey] : undefined;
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
                      : !isAnswersReleased
                        ? 'bg-primary/5 border border-primary/30 text-on-surface'
                        : isMatch
                          ? 'bg-emerald-100 text-emerald-800'
                          : 'bg-rose-100 text-rose-800'
                  }`}
                >
                  Bạn chọn: {userChoice || 'Chưa chọn'}
                </span>
                <span
                  className={`px-2 py-0.5 rounded font-bold ${
                    isAnswersReleased
                      ? 'bg-emerald-600 text-white'
                      : 'bg-amber-100 text-amber-800'
                  }`}
                >
                  Đáp án đúng:{' '}
                  {!isAnswersReleased ? 'Đáp án chưa được công bố' : correctChoice || 'Chưa có key'}
                </span>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );

  const renderShortAnswer = () => {
    const rawVal = userAns?.answerPayload?.value;
    const userShort = typeof rawVal === 'string' ? rawVal.trim() : '';
    const correctShort = isAnswersReleased ? keyInfo?.correctShortAnswer || '' : '';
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
                : !isAnswersReleased
                  ? 'bg-primary/5 border border-primary/30 text-on-surface'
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
          <span
            className={`font-mono font-bold text-sm px-2.5 py-0.5 rounded ${
              isAnswersReleased
                ? 'text-emerald-800 bg-emerald-100'
                : 'text-amber-800 bg-amber-100 font-sans text-xs'
            }`}
          >
            {!isAnswersReleased ? 'Đáp án chưa được công bố' : correctShort || 'Chưa có key'}
          </span>
        </div>
      </div>
    );
  };

  return (
    <>
      {question.questionType === 'SINGLE_CHOICE' && renderSingleChoice()}
      {question.questionType === 'TRUE_FALSE' && renderTrueFalse()}
      {question.questionType === 'MATCHING' && renderMatching()}
      {question.questionType === 'SHORT_ANSWER' && renderShortAnswer()}

      <ScorecardRedoDrillBox
        question={question}
        keyInfo={keyInfo}
        isDrillHidden={isDrillHidden}
        isDrillMode={reviewFilter === 'DRILL'}
        drillState={drillState}
        onUpdateDrill={onUpdateDrill}
      />
    </>
  );
};
