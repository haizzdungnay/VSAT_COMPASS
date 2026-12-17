import React from 'react';
import type { TicketItem, TicketStatus } from '../../services/api';
import type { FullQuestionItem } from '../../types/exam';
import { formatDifficultyVi } from '../../types/exam';
import { formatDateTime } from '../../utils/formatters';
import { MathView } from '../../components/MathView';
import {
  formatTicketTransitionLabel,
  getAllowedTicketStatuses,
  getTicketStatusBadge
} from './ticketUtils';

export interface TicketDetailPanelProps {
  ticket: TicketItem | null;
  questionDetail: FullQuestionItem | null;
  loadingQuestion: boolean;
  targetStatus: TicketStatus;
  resolverNote: string;
  submittingAction: boolean;
  onTargetStatusChange: (status: TicketStatus) => void;
  onResolverNoteChange: (value: string) => void;
  onSubmit: (e: React.FormEvent) => void;
}

export const TicketDetailPanel: React.FC<TicketDetailPanelProps> = ({
  ticket,
  questionDetail,
  loadingQuestion,
  targetStatus,
  resolverNote,
  submittingAction,
  onTargetStatusChange,
  onResolverNoteChange,
  onSubmit
}) => {
  if (!ticket) {
    return (
      <div className="lg:col-span-7">
        <div className="rounded-xl bg-surface-container-lowest border border-outline-variant/30 p-12 text-center text-outline">
          <span className="material-symbols-outlined text-[48px] text-outline/40 block mx-auto mb-3">
            contact_support
          </span>
          <h3 className="font-headline-sm text-on-surface mb-1">Chưa chọn ticket nào</h3>
          <p className="font-body-sm max-w-sm mx-auto">
            Vui lòng chọn một ticket từ danh sách bên trái để xem nội dung báo lỗi, công thức toán
            và xử lý phản hồi.
          </p>
        </div>
      </div>
    );
  }

  const statusBadge = getTicketStatusBadge(ticket.status);
  const isClosed = ticket.status === 'CLOSED';
  const allowedStatuses = getAllowedTicketStatuses(ticket.status);

  return (
    <div className="lg:col-span-7">
      <div className="space-y-5 rounded-xl bg-surface-container-lowest border border-outline-variant/30 p-6 shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-outline-variant/30 pb-4">
          <div>
            <div className="flex flex-wrap items-center gap-3">
              <h2 className="font-headline-sm text-on-surface">Ticket #{ticket.id}</h2>
              <span
                className={`px-2.5 py-0.5 rounded-full text-[11px] font-bold border ${statusBadge.className}`}
              >
                {statusBadge.label}
              </span>
            </div>
            <div className="text-[12px] text-outline mt-1">
              Gửi bởi Thí sinh #{ticket.reporterUserId} • Nhận lúc:{' '}
              {formatDateTime(ticket.createdAt)}
            </div>
          </div>
        </div>

        <div className="space-y-2">
          <label className="text-[11px] font-bold text-outline uppercase tracking-wider block">
            Nội dung báo lỗi của thí sinh:
          </label>
          <div className="p-4 rounded-xl bg-surface-container-low/70 border border-outline-variant/30 text-body-md text-on-surface leading-relaxed">
            <MathView content={ticket.message} />
          </div>
        </div>

        <div className="space-y-2">
          <div className="flex items-center justify-between">
            <label className="text-[11px] font-bold text-outline uppercase tracking-wider">
              {ticket.questionId
                ? `Thông tin câu hỏi liên kết (#${ticket.questionId})`
                : 'Câu hỏi liên kết'}
            </label>
          </div>

          {ticket.questionId ? (
            loadingQuestion ? (
              <div className="p-6 rounded-xl border border-outline-variant/30 text-center text-outline">
                <span className="material-symbols-outlined text-[24px] animate-spin text-primary block mx-auto mb-1">
                  progress_activity
                </span>
                Đang tải nội dung câu hỏi #{ticket.questionId}...
              </div>
            ) : questionDetail ? (
              <div className="p-4 rounded-xl border border-primary/20 bg-primary/2 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2 text-[12px]">
                  <span className="font-semibold text-primary">
                    Mã: {questionDetail.questionCode} • {questionDetail.subjectName || 'Toán học'}
                  </span>
                  <span className="px-2 py-0.5 rounded bg-surface border border-outline-variant/40 text-outline text-[11px]">
                    Dạng: {questionDetail.questionType} • Độ khó:{' '}
                    {formatDifficultyVi(questionDetail.difficulty)}
                  </span>
                </div>

                <div className="p-3 bg-surface rounded-lg border border-outline-variant/30 text-body-sm text-on-surface">
                  <div className="font-bold text-[11px] text-outline uppercase tracking-wider mb-1">
                    Đề bài:
                  </div>
                  <MathView content={questionDetail.questionText} />
                </div>

                {questionDetail.explanation && (
                  <div className="p-3 bg-surface rounded-lg border border-outline-variant/30 text-body-sm text-on-surface">
                    <div className="font-bold text-[11px] uppercase tracking-wider mb-1 text-emerald-700">
                      Lời giải / Hướng dẫn giải chi tiết:
                    </div>
                    <MathView content={questionDetail.explanation} />
                  </div>
                )}
              </div>
            ) : (
              <div className="p-4 rounded-xl border border-outline-variant/30 bg-surface-container-low/40 text-body-sm text-outline">
                Không tìm thấy dữ liệu chi tiết cho câu hỏi #{ticket.questionId} trên hệ thống.
              </div>
            )
          ) : (
            <div className="p-4 rounded-xl border border-dashed border-outline-variant/50 bg-surface-container-low/30 text-body-sm text-outline flex items-center gap-2">
              <span className="material-symbols-outlined text-[20px] text-outline">info</span>
              <span>
                Đây là báo lỗi chung về hệ thống hoặc phòng thi (không gắn với mã câu hỏi cụ thể).
              </span>
            </div>
          )}
        </div>

        <form onSubmit={onSubmit} className="space-y-4 pt-3 border-t border-outline-variant/30">
          <div className="flex items-center justify-between">
            <label className="text-[11px] font-bold text-outline uppercase tracking-wider">
              Phản hồi & Cập nhật trạng thái
            </label>
            {isClosed && (
              <span className="text-[11px] text-emerald-600 font-semibold flex items-center gap-1">
                <span className="material-symbols-outlined text-[14px]">lock</span>
                Ticket đã đóng
              </span>
            )}
          </div>

          <div>
            <label className="block text-[12px] font-medium text-on-surface mb-1">
              Chuyển sang trạng thái:
            </label>
            <select
              value={targetStatus}
              onChange={(e) => onTargetStatusChange(e.target.value as TicketStatus)}
              disabled={isClosed}
              className="w-full px-3 py-2 rounded-lg border border-outline-variant/60 bg-surface font-body-sm text-on-surface focus:outline-none focus:ring-2 focus:ring-primary/20 disabled:opacity-50 disabled:bg-surface-container"
            >
              {allowedStatuses.map((st) => (
                <option key={st} value={st}>
                  {formatTicketTransitionLabel(st)}
                </option>
              ))}
            </select>
            {ticket.status === 'OPEN' && (
              <p className="text-[11px] text-outline mt-1">
                Gợi ý: Chọn &quot;IN_PROGRESS&quot; khi bắt đầu rà soát câu hỏi, hoặc
                &quot;CLOSED&quot; nếu giải quyết xong ngay.
              </p>
            )}
          </div>

          <div>
            <div className="flex items-center justify-between mb-1">
              <label className="text-[12px] font-medium text-on-surface">
                Ghi chú xử lý của Quản trị viên (resolverNote):
              </label>
              <span
                className={`text-[11px] ${
                  resolverNote.length > 5000 ? 'text-rose-600 font-bold' : 'text-outline'
                }`}
              >
                {resolverNote.length} / 5000 ký tự
              </span>
            </div>
            <textarea
              rows={4}
              value={resolverNote}
              onChange={(e) => onResolverNoteChange(e.target.value)}
              placeholder="Nhập nội dung giải trình, kết quả kiểm tra hoặc hướng xử lý cho thí sinh..."
              className="w-full px-3 py-2 rounded-lg border border-outline-variant/60 bg-surface font-body-sm text-on-surface focus:outline-none focus:ring-2 focus:ring-primary/20"
            />
          </div>

          <div className="flex justify-end pt-2">
            <button
              type="submit"
              disabled={submittingAction}
              className="px-5 py-2.5 rounded-lg bg-primary text-on-primary font-label-md hover:bg-primary-container transition-colors disabled:opacity-50 flex items-center gap-2"
            >
              {submittingAction && (
                <span className="material-symbols-outlined text-[18px] animate-spin">
                  progress_activity
                </span>
              )}
              <span>{submittingAction ? 'Đang lưu...' : 'Lưu kết quả & Cập nhật'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
