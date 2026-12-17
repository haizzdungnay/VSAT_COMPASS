import React from 'react';
import type { TicketItem } from '../../services/api';
import { formatDateTime } from '../../utils/formatters';
import { getTicketStatusBadge } from './ticketUtils';

export interface TicketListPanelProps {
  tickets: TicketItem[];
  loading: boolean;
  selectedTicketId: number | null;
  page: number;
  totalPages: number;
  onSelectTicket: (ticket: TicketItem) => void;
  onPageChange: (nextPage: number) => void;
}

export const TicketListPanel: React.FC<TicketListPanelProps> = ({
  tickets,
  loading,
  selectedTicketId,
  page,
  totalPages,
  onSelectTicket,
  onPageChange
}) => {
  return (
    <div className="lg:col-span-5 space-y-3">
      <div className="rounded-xl bg-surface-container-lowest border border-outline-variant/30 overflow-hidden shadow-sm flex flex-col">
        <div className="p-3.5 border-b border-outline-variant/30 bg-surface-container-low/50 flex items-center justify-between">
          <span className="text-[11px] font-bold text-outline uppercase tracking-wider">
            Danh sách Ticket
          </span>
          <span className="text-[12px] text-outline">
            Trang {page + 1}/{totalPages}
          </span>
        </div>

        <div className="divide-y divide-outline-variant/20 max-h-[680px] overflow-y-auto">
          {loading && tickets.length === 0 ? (
            <div className="p-8 text-center text-outline">
              <span className="material-symbols-outlined text-[32px] animate-spin text-primary block mx-auto mb-2">
                progress_activity
              </span>
              Đang tải tickets...
            </div>
          ) : tickets.length === 0 ? (
            <div className="p-8 text-center text-outline">
              <span className="material-symbols-outlined text-[36px] text-outline/50 block mx-auto mb-2">
                inbox
              </span>
              Không có ticket nào trong trạng thái này.
            </div>
          ) : (
            tickets.map((t) => {
              const badge = getTicketStatusBadge(t.status);
              const isSelected = selectedTicketId === t.id;

              return (
                <div
                  key={t.id}
                  onClick={() => onSelectTicket(t)}
                  className={`p-4 cursor-pointer transition-colors ${
                    isSelected
                      ? 'bg-primary/5 border-l-4 border-l-primary'
                      : 'hover:bg-surface-container-low/60 border-l-4 border-l-transparent'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2 mb-1.5">
                    <span className="font-bold text-sm text-on-surface">Ticket #{t.id}</span>
                    <span
                      className={`px-2 py-0.5 rounded-full text-[10px] font-bold border ${badge.className}`}
                    >
                      {badge.label}
                    </span>
                  </div>

                  <div className="text-body-sm text-on-surface line-clamp-2 mb-2">{t.message}</div>

                  <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-outline">
                    <span>
                      {t.questionId ? (
                        <span className="text-primary font-semibold">Câu hỏi #{t.questionId}</span>
                      ) : (
                        <span className="italic">Lỗi chung</span>
                      )}
                      {' • '}Thí sinh #{t.reporterUserId}
                    </span>
                    <span>{formatDateTime(t.createdAt)}</span>
                  </div>
                </div>
              );
            })
          )}
        </div>

        {totalPages > 1 && (
          <div className="p-3 border-t border-outline-variant/30 flex items-center justify-between bg-surface-container-low/30">
            <button
              type="button"
              onClick={() => onPageChange(Math.max(0, page - 1))}
              disabled={page === 0 || loading}
              className="px-2.5 py-1 text-[12px] rounded border border-outline-variant/60 bg-surface font-label-md hover:bg-surface-container disabled:opacity-40"
            >
              Trước
            </button>
            <span className="text-[12px] text-outline">
              {page + 1} / {totalPages}
            </span>
            <button
              type="button"
              onClick={() => onPageChange(Math.min(totalPages - 1, page + 1))}
              disabled={page >= totalPages - 1 || loading}
              className="px-2.5 py-1 text-[12px] rounded border border-outline-variant/60 bg-surface font-label-md hover:bg-surface-container disabled:opacity-40"
            >
              Sau
            </button>
          </div>
        )}
      </div>
    </div>
  );
};
