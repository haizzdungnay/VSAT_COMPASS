import React, { useState } from 'react';
import { createStudentTicket } from '../../../services/api';
import { getErrorMessage } from '../../../utils/formatters';
import { ModalShell } from '../../../components/common/ModalShell';

export interface ReportQuestionTicketModalProps {
  isOpen: boolean;
  questionId: number | null;
  questionCode?: string;
  onClose: () => void;
}

export const ReportQuestionTicketModal: React.FC<ReportQuestionTicketModalProps> = ({
  isOpen,
  questionId,
  questionCode,
  onClose
}) => {
  const [message, setMessage] = useState<string>('');
  const [sending, setSending] = useState<boolean>(false);
  const [success, setSuccess] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const handleClose = () => {
    if (sending) return;
    setMessage('');
    setSuccess(null);
    setError(null);
    onClose();
  };

  const handleSend = async () => {
    if (!message.trim() || !questionId) return;
    setSending(true);
    setError(null);
    try {
      await createStudentTicket({
        questionId,
        message: message.trim()
      });
      setSuccess('Đã gửi phản ánh thành công! Ban chuyên môn V-SAT sẽ kiểm tra và phản hồi.');
      window.setTimeout(() => {
        setMessage('');
        setSuccess(null);
        setError(null);
        onClose();
      }, 1800);
    } catch (err: unknown) {
      setError(getErrorMessage(err, 'Gửi phản ánh thất bại, vui lòng thử lại.'));
    } finally {
      setSending(false);
    }
  };

  return (
    <ModalShell
      isOpen={isOpen}
      onClose={handleClose}
      disableClose={sending}
      maxWidthClass="max-w-md"
      ariaLabelledBy="scorecard-ticket-modal-title"
      panelClassName="p-6 shadow-xl space-y-4"
    >
      <div className="flex items-center justify-between border-b border-outline-variant/20 pb-3">
        <div className="flex items-center gap-2">
          <span className="material-symbols-outlined text-rose-600 text-[20px]">
            report_problem
          </span>
          <h3
            id="scorecard-ticket-modal-title"
            className="font-headline-sm font-bold text-sm text-on-surface"
          >
            Báo lỗi câu hỏi {questionCode ? `(${questionCode})` : ''}
          </h3>
        </div>
        <button
          type="button"
          onClick={handleClose}
          aria-label="Đóng cửa sổ báo lỗi"
          className="text-outline hover:text-on-surface"
        >
          <span className="material-symbols-outlined text-[18px]">close</span>
        </button>
      </div>

      {success ? (
        <div className="p-4 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-medium text-center space-y-2">
          <span className="material-symbols-outlined text-2xl text-emerald-600 block">
            check_circle
          </span>
          <p>{success}</p>
        </div>
      ) : (
        <div className="space-y-3">
          <p className="text-xs text-on-surface-variant">
            Vui lòng mô tả chi tiết vấn đề bạn gặp phải (sai đề bài, sai key đáp án, lỗi công thức
            hiển thị...):
          </p>
          <textarea
            value={message}
            onChange={(e) => setMessage(e.target.value)}
            rows={4}
            placeholder="Nhập nội dung phản ánh tại đây..."
            className="w-full p-3 rounded-xl border border-outline-variant/40 bg-surface text-on-surface text-xs focus:border-primary focus:ring-1 focus:ring-primary outline-none resize-none"
          />

          {error && <p className="text-xs text-rose-600 font-semibold">{error}</p>}

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={handleClose}
              className="px-3 py-1.5 rounded-lg text-xs font-semibold text-outline hover:bg-surface-container-high transition-colors"
            >
              Hủy
            </button>
            <button
              type="button"
              onClick={() => void handleSend()}
              disabled={sending || !message.trim()}
              className="px-4 py-1.5 rounded-lg bg-primary text-on-primary text-xs font-bold hover:bg-primary/90 transition-colors disabled:opacity-50 flex items-center gap-1.5"
            >
              {sending ? (
                <>
                  <span className="material-symbols-outlined text-[15px] animate-spin">sync</span>
                  <span>Đang gửi...</span>
                </>
              ) : (
                <>
                  <span className="material-symbols-outlined text-[15px]">send</span>
                  <span>Gửi phản ánh</span>
                </>
              )}
            </button>
          </div>
        </div>
      )}
    </ModalShell>
  );
};
