import React from 'react';
import type { FullQuestionItem } from '../../types/exam';
import { resolveMediaUrl } from '../../services/api';
import { MathView } from '../../components/MathView';
import { ModalShell } from '../../components/common/ModalShell';
import {
  formatQuestionStatusVi,
  getQuestionStatusBadge,
  getQuestionTypeMeta
} from '../../utils/questionLabels';

export interface ReviewQuestionDetailModalProps {
  question: FullQuestionItem | null;
  comment: string;
  onCommentChange: (value: string) => void;
  errorMessage: string | null;
  submittingAction: boolean;
  onClose: () => void;
  onApprove: (id: number) => void;
  onRequestRevision: (id: number) => void;
  onReject: (id: number) => void;
}

export const ReviewQuestionDetailModal: React.FC<ReviewQuestionDetailModalProps> = ({
  question,
  comment,
  onCommentChange,
  errorMessage,
  submittingAction,
  onClose,
  onApprove,
  onRequestRevision,
  onReject
}) => {
  if (!question) {
    return null;
  }

  const typeMeta = getQuestionTypeMeta(question.questionType);
  const statusMeta = getQuestionStatusBadge(question.status);
  const rawAudioUrl = question.audioUrl || question.questionGroup?.audioUrl;
  const resolvedAudioUrl = rawAudioUrl ? resolveMediaUrl(rawAudioUrl) || rawAudioUrl : null;

  const header = (
    <div className="p-space-lg border-b border-outline-variant/20 flex items-center justify-between bg-surface-container-low/40">
      <div className="flex items-center gap-3 flex-wrap">
        <span
          id="review-question-modal-title"
          className="font-mono text-headline-sm font-bold text-primary"
        >
          {question.questionCode}
        </span>
        <span className={`px-2 py-0.5 rounded-md font-label-sm text-[11px] border ${typeMeta.badgeClass}`}>
          {typeMeta.shortLabel}
        </span>
        <span
          className={`inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full font-label-sm text-label-sm border ${statusMeta.badgeClass}`}
        >
          <span className={`w-1.5 h-1.5 rounded-full ${statusMeta.dotClass}`} />
          {statusMeta.label}
        </span>
      </div>
      <button
        type="button"
        onClick={onClose}
        disabled={submittingAction}
        aria-label="Đóng chi tiết câu hỏi"
        className="w-8 h-8 rounded-lg flex items-center justify-center text-outline hover:bg-surface-container hover:text-on-surface transition-colors disabled:opacity-50"
      >
        <span className="material-symbols-outlined text-[20px]">close</span>
      </button>
    </div>
  );

  const footer = (
    <div className="p-space-lg border-t border-outline-variant/20 bg-surface-container-low/40 flex flex-col sm:flex-row items-center justify-between gap-space-sm">
      <button
        type="button"
        onClick={onClose}
        disabled={submittingAction}
        className="w-full sm:w-auto px-4 py-2 rounded-lg bg-surface-container hover:bg-surface-container-high text-on-surface font-label-md transition-colors disabled:opacity-50"
      >
        Đóng
      </button>

      {question.status === 'PENDING_REVIEW' && (
        <div className="w-full sm:w-auto flex items-center gap-2 flex-wrap justify-end">
          <button
            type="button"
            disabled={submittingAction}
            onClick={() => onReject(question.id)}
            className="px-3.5 py-2 rounded-lg bg-rose-50 text-rose-700 hover:bg-rose-100 border border-rose-200 font-label-md flex items-center gap-1.5 transition-colors disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">cancel</span>
            <span>Từ chối</span>
          </button>

          <button
            type="button"
            disabled={submittingAction}
            onClick={() => onRequestRevision(question.id)}
            className="px-3.5 py-2 rounded-lg bg-amber-50 text-amber-800 hover:bg-amber-100 border border-amber-200 font-label-md flex items-center gap-1.5 transition-colors disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">edit_note</span>
            <span>Yêu cầu sửa</span>
          </button>

          <button
            type="button"
            disabled={submittingAction}
            onClick={() => onApprove(question.id)}
            className="px-4 py-2 rounded-lg bg-emerald-600 text-white hover:bg-emerald-700 font-label-md font-medium flex items-center gap-1.5 shadow-sm transition-colors disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">check_circle</span>
            <span>Phê duyệt</span>
          </button>
        </div>
      )}
    </div>
  );

  return (
    <ModalShell
      isOpen
      onClose={onClose}
      disableClose={submittingAction}
      maxWidthClass="max-w-3xl"
      backdropClassName="overflow-y-auto"
      panelClassName="my-8 animate-in fade-in zoom-in-95 duration-150"
      ariaLabelledBy="review-question-modal-title"
      header={header}
      footer={footer}
    >
      <div className="p-space-lg space-y-space-md max-h-[70vh] overflow-y-auto">
        {question.questionGroup &&
          (question.questionGroup.title || question.questionGroup.passageText) && (
            <div className="p-4 rounded-xl bg-slate-50 border border-slate-200 space-y-2">
              <div className="flex items-center gap-2 text-primary font-label-sm font-bold uppercase tracking-wider text-[11px]">
                <span className="material-symbols-outlined text-[16px]">menu_book</span>
                <span>{question.questionGroup.title || 'Ngữ liệu chung / Đoạn văn đọc hiểu'}</span>
                {question.questionGroup.code && (
                  <span className="text-outline font-mono text-[10px] font-normal">
                    ({question.questionGroup.code})
                  </span>
                )}
              </div>
              {question.questionGroup.passageText && (
                <div className="text-body-sm text-on-surface leading-relaxed">
                  <MathView content={question.questionGroup.passageText} />
                </div>
              )}
              {question.questionGroup.imageUrl && (
                <div className="mt-2">
                  <img
                    src={
                      resolveMediaUrl(question.questionGroup.imageUrl) ||
                      question.questionGroup.imageUrl
                    }
                    alt="Passage illustration"
                    className="max-h-60 rounded-lg border border-outline-variant/30 object-contain"
                  />
                </div>
              )}
            </div>
          )}

        {resolvedAudioUrl && (
          <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 space-y-1.5">
            <div className="text-[12px] font-bold text-primary flex items-center gap-1.5">
              <span className="material-symbols-outlined text-[16px]">headphones</span>
              <span>Bài nghe Tiếng Anh (Audio Listening):</span>
            </div>
            <audio controls preload="none" src={resolvedAudioUrl} className="w-full h-8" />
          </div>
        )}

        <div className="space-y-2">
          <span className="font-label-sm uppercase text-[11px] text-outline font-bold tracking-wider">
            Nội dung câu hỏi:
          </span>
          <div className="p-4 rounded-xl bg-surface border border-outline-variant/30 text-body-md text-on-surface leading-relaxed space-y-3">
            <MathView content={question.questionText || '(Trống)'} />
            {question.imageUrl && (
              <img
                src={resolveMediaUrl(question.imageUrl) || question.imageUrl}
                alt="Hình minh họa câu hỏi"
                className="max-h-64 rounded-lg border border-outline-variant/30 object-contain bg-white"
              />
            )}
          </div>
        </div>

        {question.options && question.options.length > 0 && (
          <div className="space-y-2">
            <span className="font-label-sm uppercase text-[11px] text-outline font-bold tracking-wider">
              Các lựa chọn:
            </span>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
              {question.options.map((opt, i) => (
                <div
                  key={i}
                  className={`p-3 rounded-lg border flex items-start gap-2.5 ${
                    opt.isCorrect
                      ? 'bg-emerald-50 border-emerald-300 text-emerald-900'
                      : 'bg-surface-container-low border-outline-variant/30 text-on-surface'
                  }`}
                >
                  <span
                    className={`w-6 h-6 rounded flex items-center justify-center font-bold text-[12px] flex-shrink-0 ${
                      opt.isCorrect
                        ? 'bg-emerald-600 text-white'
                        : 'bg-surface-container-high text-outline'
                    }`}
                  >
                    {opt.label || String.fromCharCode(65 + i)}
                  </span>
                  <div className="flex-1 text-body-sm">
                    <MathView content={opt.text} />
                  </div>
                  {opt.isCorrect && (
                    <span className="material-symbols-outlined text-emerald-600 text-[18px]">
                      check_circle
                    </span>
                  )}
                </div>
              ))}
            </div>
          </div>
        )}

        {question.trueFalseItems && question.trueFalseItems.length > 0 && (
          <div className="space-y-2">
            <span className="font-label-sm uppercase text-[11px] text-outline font-bold tracking-wider">
              Các mệnh đề (Đúng / Sai):
            </span>
            <div className="space-y-2">
              {question.trueFalseItems.map((item, idx) => (
                <div
                  key={idx}
                  className="p-3 rounded-lg border border-outline-variant/30 bg-surface-container-low flex items-center justify-between gap-3"
                >
                  <div className="flex items-start gap-2.5 flex-1">
                    <span className="w-6 h-6 rounded bg-surface-container-high text-on-surface-variant font-bold text-[12px] flex items-center justify-center flex-shrink-0">
                      {item.key || String.fromCharCode(97 + idx)}
                    </span>
                    <div className="text-body-sm text-on-surface">
                      <MathView content={item.text} />
                    </div>
                  </div>
                  <span
                    className={`px-2.5 py-1 rounded-md text-[12px] font-bold whitespace-nowrap ${
                      item.isCorrect
                        ? 'bg-emerald-100 text-emerald-800 border border-emerald-300'
                        : 'bg-rose-100 text-rose-800 border border-rose-300'
                    }`}
                  >
                    {item.isCorrect ? 'ĐÚNG' : 'SAI'}
                  </span>
                </div>
              ))}
            </div>
          </div>
        )}

        {question.matchingPairs && question.matchingPairs.length > 0 && (
          <div className="space-y-2">
            <span className="font-label-sm uppercase text-[11px] text-outline font-bold tracking-wider">
              Các cặp ghép nối:
            </span>
            <div className="space-y-2">
              {question.matchingPairs.map((pair, idx) => (
                <div
                  key={idx}
                  className="p-3 rounded-lg border border-outline-variant/30 bg-surface-container-low grid grid-cols-1 md:grid-cols-2 gap-3 items-center"
                >
                  <div className="p-2 rounded bg-surface border border-outline-variant/20 text-body-sm text-on-surface">
                    <span className="text-[11px] text-outline font-bold block mb-1">
                      Vế A ({idx + 1}):
                    </span>
                    <MathView content={pair.left} />
                  </div>
                  <div className="p-2 rounded bg-emerald-50 border border-emerald-200 text-body-sm text-emerald-950">
                    <span className="text-[11px] text-emerald-700 font-bold block mb-1">
                      Ghép với Vế B:
                    </span>
                    <MathView content={pair.right} />
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}

        {question.shortAnswerKey && (
          <div className="space-y-2">
            <span className="font-label-sm uppercase text-[11px] text-outline font-bold tracking-wider">
              Đáp án điền số / điền khuyết:
            </span>
            <div className="p-3.5 rounded-lg border border-emerald-300 bg-emerald-50 text-emerald-950 flex items-center gap-4 flex-wrap">
              <div>
                <span className="text-[11px] text-emerald-700 font-bold block">Đáp án chuẩn:</span>
                <span className="font-mono font-bold text-base">
                  {question.shortAnswerKey.acceptedAnswer}
                </span>
              </div>
              {question.shortAnswerKey.tolerance !== undefined && (
                <div>
                  <span className="text-[11px] text-emerald-700 font-bold block">
                    Sai số cho phép:
                  </span>
                  <span className="font-mono text-sm">±{question.shortAnswerKey.tolerance}</span>
                </div>
              )}
              {question.shortAnswerKey.unit && (
                <div>
                  <span className="text-[11px] text-emerald-700 font-bold block">Đơn vị:</span>
                  <span className="font-mono text-sm">{question.shortAnswerKey.unit}</span>
                </div>
              )}
            </div>
          </div>
        )}

        {question.explanation && (
          <div className="space-y-2">
            <span className="font-label-sm uppercase text-[11px] text-outline font-bold tracking-wider flex items-center gap-1">
              <span className="material-symbols-outlined text-[14px] text-primary">lightbulb</span>
              Lời giải chi tiết:
            </span>
            <div className="p-3.5 rounded-xl bg-blue-50/60 border border-blue-200/60 text-body-sm text-blue-950 leading-relaxed">
              <MathView content={question.explanation} />
            </div>
          </div>
        )}

        {question.status === 'PENDING_REVIEW' ? (
          <div className="pt-2 border-t border-outline-variant/20 space-y-2">
            <div className="flex items-center justify-between">
              <label className="block font-label-sm font-medium text-on-surface">
                Nhận xét / Lý do duyệt / Yêu cầu sửa đổi:
              </label>
              <span
                className={`text-[11px] font-mono ${
                  comment.length > 2000 ? 'text-rose-600 font-bold' : 'text-outline'
                }`}
              >
                {comment.length}/2000
              </span>
            </div>
            <textarea
              value={comment}
              maxLength={2000}
              onChange={(e) => onCommentChange(e.target.value)}
              placeholder="Bắt buộc khi yêu cầu sửa hoặc từ chối; không bắt buộc khi phê duyệt..."
              rows={3}
              className="w-full p-3 rounded-xl border border-outline-variant/40 bg-surface-container-lowest font-body-sm text-on-surface placeholder:text-outline focus:outline-none focus:border-primary focus:ring-1 focus:ring-primary"
            />
            {errorMessage && (
              <p className="font-label-sm text-rose-600 flex items-center gap-1">
                <span className="material-symbols-outlined text-[16px]">error</span>
                {errorMessage}
              </p>
            )}
          </div>
        ) : (
          <div className="p-3 rounded-xl bg-surface-container border border-outline-variant/30 text-outline font-body-sm flex items-center gap-2">
            <span className="material-symbols-outlined text-[18px]">info</span>
            <span>
              Câu hỏi này đang ở trạng thái{' '}
              <strong>{formatQuestionStatusVi(question.status)}</strong>, chỉ có câu hỏi ở trạng
              thái <strong>Chờ duyệt</strong> mới có thể thao tác duyệt.
            </span>
          </div>
        )}
      </div>
    </ModalShell>
  );
};
