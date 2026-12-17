import React from 'react';
import type { TransactionItem } from '../../types/commerce';
import { formatVndStrict } from '../../utils/cbt';
import { ModalShell } from '../../components/common/ModalShell';

export interface TransactionActionModalProps {
  actionModal: {
    tx: TransactionItem;
    type: 'APPROVE' | 'REJECT';
  } | null;
  actionNote: string;
  submittingAction: boolean;
  onActionNoteChange: (value: string) => void;
  onClose: () => void;
  onSubmit: (e: React.FormEvent) => void;
}

export const TransactionActionModal: React.FC<TransactionActionModalProps> = ({
  actionModal,
  actionNote,
  submittingAction,
  onActionNoteChange,
  onClose,
  onSubmit
}) => {
  if (!actionModal) {
    return null;
  }

  const header = (
    <div className="p-5 border-b border-outline-variant/20 bg-surface-container-low/50">
      <h3 id="tx-action-modal-title" className="font-bold text-base text-on-surface">
        {actionModal.type === 'APPROVE'
          ? 'Xác nhận duyệt giao dịch thủ công'
          : 'Xác nhận từ chối giao dịch'}
      </h3>
      <p className="text-xs text-outline mt-1">
        Mã đơn:{' '}
        <strong className="font-mono text-primary">{actionModal.tx.transactionCode}</strong> · Cần
        thu: {formatVndStrict(actionModal.tx.amount)}
        {actionModal.tx.receivedAmount !== null && actionModal.tx.receivedAmount !== undefined && (
          <>
            {' '}
            ·{' '}
            <strong className="text-amber-700">
              Thực nhận: {formatVndStrict(actionModal.tx.receivedAmount)}
            </strong>
          </>
        )}
      </p>
    </div>
  );

  return (
    <ModalShell
      isOpen
      onClose={onClose}
      disableClose={submittingAction}
      maxWidthClass="max-w-md"
      ariaLabelledBy="tx-action-modal-title"
      header={header}
    >
      <form onSubmit={onSubmit} className="p-5 space-y-4 text-xs">
        <div className="space-y-1.5">
          <label className="font-bold text-on-surface">
            Ghi chú đối soát (
            {actionModal.type === 'REJECT' ? 'khuyến nghị nhập lý do' : 'tùy chọn'})
          </label>
          <textarea
            rows={3}
            value={actionNote}
            onChange={(e) => onActionNoteChange(e.target.value)}
            placeholder={
              actionModal.type === 'APPROVE'
                ? 'VD: Đã kiểm tra sao kê ngân hàng MB lúc 14:20...'
                : 'VD: Không tìm thấy giao dịch chuyển khoản tương ứng...'
            }
            className="w-full p-3 rounded-xl border border-outline-variant/50 bg-surface-container-low outline-none focus:border-primary"
          />
        </div>

        <div className="flex justify-end gap-2">
          <button
            type="button"
            onClick={onClose}
            disabled={submittingAction}
            className="px-4 py-2 rounded-xl border border-outline-variant/40 text-outline font-bold disabled:opacity-50"
          >
            Hủy
          </button>
          <button
            type="submit"
            disabled={submittingAction}
            className={`px-4 py-2 rounded-xl text-white font-bold disabled:opacity-50 ${
              actionModal.type === 'APPROVE'
                ? 'bg-emerald-600 hover:bg-emerald-700'
                : 'bg-rose-600 hover:bg-rose-700'
            }`}
          >
            {submittingAction
              ? 'Đang xử lý...'
              : actionModal.type === 'APPROVE'
                ? 'Xác nhận duyệt & Cấp quyền'
                : 'Xác nhận từ chối'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};
