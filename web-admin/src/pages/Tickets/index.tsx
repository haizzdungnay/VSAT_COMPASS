import React, { useEffect, useState } from 'react';
import type { TicketItem, TicketPageResult, TicketStatus } from '../../services/api';
import type { FullQuestionItem } from '../../types/exam';
import { fetchQuestionDetail, fetchTickets, updateTicket } from '../../services/api';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { getErrorMessage } from '../../utils/formatters';
import { getDefaultNextTicketStatus, TICKET_STATUS_OPTIONS } from './ticketUtils';
import { TicketListPanel } from './TicketListPanel';
import { TicketDetailPanel } from './TicketDetailPanel';

const EMPTY_TICKET_PAGE: TicketPageResult = {
  content: [],
  totalElements: 0,
  totalPages: 1,
  page: 0,
  size: 20
};

export const TicketsPage: React.FC = () => {
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [page, setPage] = useState<number>(0);

  const [selectedTicket, setSelectedTicket] = useState<TicketItem | null>(null);
  const [questionDetail, setQuestionDetail] = useState<FullQuestionItem | null>(null);
  const [loadingQuestion, setLoadingQuestion] = useState<boolean>(false);

  const [targetStatus, setTargetStatus] = useState<TicketStatus>('IN_PROGRESS');
  const [resolverNote, setResolverNote] = useState<string>('');
  const [submittingAction, setSubmittingAction] = useState<boolean>(false);

  const [actionError, setActionError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const {
    data: ticketPage,
    loading,
    error: fetchError,
    reload: loadTickets,
    setData: setTicketPage
  } = useAsyncResource<TicketPageResult>(
    () => fetchTickets({ status: statusFilter, page, size: 20 }),
    [statusFilter, page],
    {
      initialData: EMPTY_TICKET_PAGE,
      resetOnError: true,
      fallbackError: 'Không thể tải danh sách ticket từ máy chủ.'
    }
  );

  const displayedError = actionError || fetchError;

  useEffect(() => {
    const qId = selectedTicket?.questionId;
    if (!qId) return;

    let ignore = false;
    fetchQuestionDetail(qId)
      .then((detail) => {
        if (!ignore) setQuestionDetail(detail);
      })
      .catch(() => {
        if (!ignore) setQuestionDetail(null);
      })
      .finally(() => {
        if (!ignore) setLoadingQuestion(false);
      });
    return () => {
      ignore = true;
    };
  }, [selectedTicket?.questionId]);

  const handleSelectTicket = (ticket: TicketItem) => {
    setSelectedTicket(ticket);
    setResolverNote(ticket.resolverNote || '');
    setQuestionDetail(null);
    setLoadingQuestion(Boolean(ticket.questionId));
    setTargetStatus(getDefaultNextTicketStatus(ticket.status));
    setActionError(null);
    setSuccessMessage(null);
  };

  const handleUpdateTicket = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedTicket) return;

    if (resolverNote.length > 5000) {
      setActionError('Nội dung phản hồi không được vượt quá 5000 ký tự.');
      return;
    }

    setSubmittingAction(true);
    setActionError(null);
    setSuccessMessage(null);
    try {
      const res = await updateTicket(selectedTicket.id, {
        status: targetStatus,
        resolverNote: resolverNote.trim() || undefined
      });
      if (res.ok && res.data) {
        const updated = res.data;
        setSuccessMessage('Đã cập nhật trạng thái ticket và lưu ghi chú thành công.');
        setSelectedTicket(updated);
        setTicketPage((prev) => ({
          ...prev,
          content: prev.content.map((item) => (item.id === updated.id ? updated : item))
        }));
      } else {
        setActionError(res.message || 'Không thể cập nhật ticket.');
      }
    } catch (err: unknown) {
      setActionError(getErrorMessage(err, 'Không thể cập nhật ticket.'));
    } finally {
      setSubmittingAction(false);
    }
  };

  return (
    <div className="p-margin space-y-6">
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <h1 className="font-headline-lg text-on-surface">Báo lỗi học thuật & Ticket</h1>
          <p className="font-body-md text-outline mt-1">
            Xử lý khiếu nại đề thi, báo lỗi công thức toán KaTeX và phản hồi cho thí sinh.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => {
              setPage(0);
              void loadTickets();
            }}
            disabled={loading}
            className="flex items-center gap-1.5 px-3 py-2 rounded-lg border border-outline-variant/60 bg-surface-container-lowest text-on-surface hover:bg-surface-container font-label-md transition-colors"
          >
            <span className={`material-symbols-outlined text-[18px] ${loading ? 'animate-spin' : ''}`}>
              refresh
            </span>
            <span>Làm mới</span>
          </button>
        </div>
      </div>

      {displayedError && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-300 text-rose-800 flex items-start gap-3">
          <span className="material-symbols-outlined text-[22px] flex-shrink-0 text-rose-600">
            error
          </span>
          <div className="flex-1 text-body-md">
            <span className="font-bold">Lỗi: </span>
            {displayedError}
          </div>
          {actionError && (
            <button
              type="button"
              onClick={() => setActionError(null)}
              className="text-rose-600 hover:text-rose-800 text-body-sm font-semibold"
            >
              Đóng
            </button>
          )}
        </div>
      )}

      {successMessage && (
        <div className="p-4 rounded-xl bg-emerald-50 border border-emerald-300 text-emerald-800 flex items-start gap-3">
          <span className="material-symbols-outlined text-[22px] flex-shrink-0 text-emerald-600">
            check_circle
          </span>
          <div className="flex-1 text-body-md">
            <span className="font-bold">Thành công: </span>
            {successMessage}
          </div>
          <button
            type="button"
            onClick={() => setSuccessMessage(null)}
            className="text-emerald-600 hover:text-emerald-800 text-body-sm font-semibold"
          >
            Đóng
          </button>
        </div>
      )}

      <div className="p-4 rounded-xl bg-surface-container-lowest border border-outline-variant/30 flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-3">
          <span className="text-[11px] font-bold text-outline uppercase tracking-wider">
            Lọc theo trạng thái:
          </span>
          <select
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setPage(0);
            }}
            className="px-3 py-2 rounded-lg border border-outline-variant/60 bg-surface font-body-sm text-on-surface focus:outline-none focus:ring-2 focus:ring-primary/20"
          >
            {TICKET_STATUS_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>
        <div className="text-body-sm text-outline">
          Tổng cộng:{' '}
          <span className="font-semibold text-on-surface">{ticketPage.totalElements}</span> tickets
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <TicketListPanel
          tickets={ticketPage.content}
          loading={loading}
          selectedTicketId={selectedTicket?.id ?? null}
          page={page}
          totalPages={Math.max(1, ticketPage.totalPages || 1)}
          onSelectTicket={handleSelectTicket}
          onPageChange={setPage}
        />

        <TicketDetailPanel
          ticket={selectedTicket}
          questionDetail={questionDetail}
          loadingQuestion={loadingQuestion}
          targetStatus={targetStatus}
          resolverNote={resolverNote}
          submittingAction={submittingAction}
          onTargetStatusChange={setTargetStatus}
          onResolverNoteChange={setResolverNote}
          onSubmit={(e) => void handleUpdateTicket(e)}
        />
      </div>
    </div>
  );
};

export default TicketsPage;
