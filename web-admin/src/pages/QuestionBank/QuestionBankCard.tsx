import React from 'react';
import type { FullQuestionItem } from '../../types/exam';
import { resolveMediaUrl } from '../../services/api';
import { MathView } from '../../components/MathView';
import {
  formatCognitiveLevelVi,
  formatDifficultyVi,
  getQuestionStatusBadge,
  getQuestionTypeMeta
} from '../../utils/questionLabels';

export interface QuestionBankCardProps {
  question: FullQuestionItem;
  canModerate: boolean;
  isBusy: boolean;
  onEdit: (id: number) => void;
  onApprove: (id: number) => void;
  onReject: (id: number) => void;
  onSubmitForReview: (id: number) => void;
}

export const QuestionBankCard: React.FC<QuestionBankCardProps> = ({
  question: q,
  canModerate,
  isBusy,
  onEdit,
  onApprove,
  onReject,
  onSubmitForReview
}) => {
  const typeMeta = getQuestionTypeMeta(q.questionType);
  const statusMeta = getQuestionStatusBadge(q.status);
  const rawAudio = q.audioUrl || q.questionGroup?.audioUrl;
  const effectiveAudio = resolveMediaUrl(rawAudio);
  const resolvedImg = resolveMediaUrl(q.imageUrl);

  return (
    <div className="bg-surface-container-lowest rounded-xl p-space-md border border-outline-variant/30 shadow-sm space-y-3 hover:border-primary/50 transition-all">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 border-b border-outline-variant/20 pb-2">
        <div className="flex items-center gap-2 flex-wrap">
          <span className="font-mono text-[12px] font-bold text-primary">{q.questionCode}</span>
          <span className={`px-2 py-0.5 rounded text-[11px] font-bold border ${typeMeta.badgeClass}`}>
            {typeMeta.partLabel}
          </span>
          <span className="text-[12px] text-outline">
            {q.subjectName || 'Toán học'} • {q.topicName || 'Chung'}
          </span>
          <span className="px-1.5 py-0.5 rounded bg-surface-container text-on-surface-variant text-[11px]">
            {formatDifficultyVi(q.difficulty)}
          </span>
          <span className="px-1.5 py-0.5 rounded bg-surface-container text-on-surface-variant text-[11px]">
            {formatCognitiveLevelVi(q.cognitiveLevel)}
          </span>
          {q.lockVersion !== undefined && (
            <span className="font-mono text-[10px] text-outline">v{q.lockVersion}</span>
          )}
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <span className="font-mono text-[11px] font-bold text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded">
            Điểm: 6.0đ
          </span>
          <span
            className={`px-2 py-0.5 rounded-full text-[10px] font-bold border ${statusMeta.badgeClass}`}
          >
            {statusMeta.label}
          </span>
          <button
            type="button"
            onClick={() => onEdit(q.id)}
            className="px-2.5 py-1 rounded bg-primary/10 hover:bg-primary/20 text-primary text-xs font-bold transition-all flex items-center gap-1"
          >
            <span className="material-symbols-outlined text-[14px]">edit</span>
            <span>Sửa</span>
          </button>
        </div>
      </div>

      {effectiveAudio && (
        <div className="p-2.5 rounded-lg bg-surface-container-low border border-outline-variant/30 space-y-1">
          <div className="text-[11px] font-bold text-primary flex items-center gap-1.5">
            <span className="material-symbols-outlined text-[16px]">headphones</span>
            <span>Bài nghe Tiếng Anh (Audio Listening):</span>
          </div>
          <audio controls preload="none" src={effectiveAudio} className="w-full h-8" />
        </div>
      )}

      <div className="text-body-md font-medium text-on-surface leading-relaxed space-y-2">
        <MathView content={q.questionText} />
        {resolvedImg && (
          <img
            src={resolvedImg}
            alt={`Hình minh họa ${q.questionCode}`}
            className="max-h-48 rounded-lg border border-outline-variant/30 object-contain bg-white"
          />
        )}
      </div>

      {q.questionType === 'TRUE_FALSE' && q.trueFalseItems && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-2 pt-1">
          {q.trueFalseItems.map((sub) => (
            <div
              key={sub.key}
              className="p-2 rounded bg-surface-container-low border border-outline-variant/20 flex items-center justify-between text-body-sm gap-2"
            >
              <div className="flex items-center gap-1.5 min-w-0">
                <span className="font-bold text-primary font-mono">{sub.key})</span>
                <MathView content={sub.text} className="truncate" />
              </div>
              <span
                className={`px-2 py-0.5 rounded text-[10px] font-bold shrink-0 ${
                  sub.isCorrect ? 'bg-emerald-100 text-emerald-800' : 'bg-red-100 text-red-800'
                }`}
              >
                {sub.isCorrect ? 'Đúng' : 'Sai'}
              </span>
            </div>
          ))}
        </div>
      )}

      {q.questionType === 'SINGLE_CHOICE' && q.options && (
        <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-4 gap-2 pt-1 text-body-sm">
          {q.options.map((opt) => (
            <div
              key={opt.label}
              className={`p-2 rounded border ${
                opt.isCorrect
                  ? 'bg-emerald-50 border-emerald-300 font-semibold text-emerald-900'
                  : 'bg-surface-container-low border-outline-variant/20'
              }`}
            >
              <span className="font-mono font-bold mr-1">{opt.label}.</span>
              <MathView content={opt.text} />
            </div>
          ))}
        </div>
      )}

      {q.questionType === 'MATCHING' && q.matchingPairs && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-2 pt-1 text-body-sm">
          {q.matchingPairs.map((pair, idx) => (
            <div
              key={idx}
              className="p-2 rounded bg-surface-container-low border border-outline-variant/20 flex items-center justify-between"
            >
              <MathView content={pair.left} />
              <span className="text-outline mx-2">⇄</span>
              <MathView content={pair.right} className="font-semibold text-emerald-800" />
            </div>
          ))}
        </div>
      )}

      {q.questionType === 'SHORT_ANSWER' && q.shortAnswerKey && (
        <div className="p-2 rounded bg-emerald-50/60 border border-emerald-200 text-body-sm font-mono flex items-center gap-3">
          <span className="font-bold text-emerald-900">
            Đáp án chuẩn: {q.shortAnswerKey.acceptedAnswer} {q.shortAnswerKey.unit}
          </span>
          {q.shortAnswerKey.tolerance !== undefined && (
            <span className="text-[11px] text-emerald-700">
              (Dung sai: ±{q.shortAnswerKey.tolerance})
            </span>
          )}
        </div>
      )}

      {q.explanation && (
        <div className="p-2.5 rounded-lg bg-surface-container text-body-sm border border-outline-variant/20 text-on-surface-variant">
          <span className="font-bold text-primary block text-[11px] uppercase tracking-wider mb-0.5">
            Hướng dẫn giải & Lập luận:
          </span>
          <MathView content={q.explanation} />
        </div>
      )}

      {canModerate && q.status === 'PENDING_REVIEW' && (
        <div className="flex items-center justify-end gap-2 pt-2 border-t border-outline-variant/20">
          <button
            type="button"
            disabled={isBusy}
            onClick={() => onReject(q.id)}
            className="h-8 px-3 rounded bg-surface-container hover:bg-surface-container-high text-red-600 text-label-sm font-semibold transition-colors disabled:opacity-50"
          >
            Từ chối
          </button>
          <button
            type="button"
            disabled={isBusy}
            onClick={() => onApprove(q.id)}
            className="h-8 px-3 rounded bg-emerald-600 hover:bg-emerald-700 text-white text-label-sm font-bold shadow-sm transition-colors disabled:opacity-50"
          >
            {isBusy ? 'Đang xử lý...' : 'Duyệt câu hỏi'}
          </button>
        </div>
      )}
      {(q.status === 'DRAFT' || q.status === 'NEEDS_REVISION') && (
        <div className="flex items-center justify-end gap-2 pt-2 border-t border-outline-variant/20">
          <button
            type="button"
            disabled={isBusy}
            onClick={() => onSubmitForReview(q.id)}
            className="h-8 px-3 rounded bg-primary/10 hover:bg-primary/20 text-primary text-label-sm font-bold transition-colors disabled:opacity-50"
          >
            {isBusy ? 'Đang gửi...' : 'Gửi duyệt'}
          </button>
        </div>
      )}
    </div>
  );
};
