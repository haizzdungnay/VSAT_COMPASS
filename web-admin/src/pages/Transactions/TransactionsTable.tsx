import React from 'react';
import type { TransactionItem } from '../../types/commerce';
import { formatTransactionStatusVi, formatVndStrict } from '../../utils/cbt';
import { formatDateTime } from '../../utils/formatters';
import { PaginationBar } from '../../components/common/PaginationBar';

export interface TransactionsTableProps {
  transactions: TransactionItem[];
  loading: boolean;
  page: number;
  totalPages: number;
  totalElements: number;
  onPageChange: (nextPage: number) => void;
  onOpenAction: (tx: TransactionItem, type: 'APPROVE' | 'REJECT') => void;
}

export const TransactionsTable: React.FC<TransactionsTableProps> = ({
  transactions,
  loading,
  page,
  totalPages,
  totalElements,
  onPageChange,
  onOpenAction
}) => {
  return (
    <div className="rounded-2xl bg-surface-container-lowest border border-outline-variant/30 overflow-hidden shadow-sm">
      {loading ? (
        <div className="p-12 text-center text-outline text-sm">Đang tải danh sách đơn hàng...</div>
      ) : transactions.length === 0 ? (
        <div className="p-12 text-center text-outline text-sm">
          Không có đơn hàng nào khớp với bộ lọc hiện tại.
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs border-collapse">
            <thead>
              <tr className="border-b border-outline-variant/20 bg-surface-container-low text-[11px] font-bold text-outline uppercase">
                <th className="p-3.5">Mã đơn</th>
                <th className="p-3.5">User ID</th>
                <th className="p-3.5">Nội dung / Đối tượng</th>
                <th className="p-3.5">Số tiền</th>
                <th className="p-3.5">Trạng thái</th>
                <th className="p-3.5">Thời gian</th>
                <th className="p-3.5 text-right">Đối soát</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant/15">
              {transactions.map((tx) => {
                const badge = formatTransactionStatusVi(tx.status);
                const canApprove =
                  tx.status === 'PENDING' ||
                  tx.status === 'MANUAL_REVIEW' ||
                  tx.status === 'EXPIRED';
                const canReject = tx.status === 'PENDING' || tx.status === 'MANUAL_REVIEW';
                const hasReceivedAmount =
                  tx.receivedAmount !== null && tx.receivedAmount !== undefined;
                const amountDiff = hasReceivedAmount
                  ? Number(tx.receivedAmount) - Number(tx.amount)
                  : 0;
                return (
                  <tr key={tx.id} className="hover:bg-surface-container-low/40">
                    <td className="p-3.5 font-mono font-bold text-primary whitespace-nowrap">
                      {tx.transactionCode}
                    </td>
                    <td className="p-3.5 font-mono text-on-surface whitespace-nowrap">
                      #{tx.userId}
                    </td>
                    <td className="p-3.5 max-w-xs">
                      <div className="font-semibold text-on-surface line-clamp-2">
                        {tx.description ||
                          `${tx.transactionType} ${
                            tx.packageId
                              ? `Gói #${tx.packageId}`
                              : tx.examId
                                ? `Đề #${tx.examId}`
                                : ''
                          }`}
                      </div>
                      <div className="text-[11px] text-outline">
                        {tx.paymentMethod || 'VIETQR'}{' '}
                        {tx.providerTxId ? `· Ref: ${tx.providerTxId}` : ''}
                      </div>
                    </td>
                    <td className="p-3.5 font-mono whitespace-nowrap">
                      <div className="font-bold text-on-surface">{formatVndStrict(tx.amount)}</div>
                      {hasReceivedAmount && (
                        <div
                          className={`text-[11px] font-semibold mt-0.5 ${
                            amountDiff < 0
                              ? 'text-rose-700'
                              : amountDiff > 0
                                ? 'text-amber-700'
                                : 'text-emerald-700'
                          }`}
                        >
                          Thực nhận: {formatVndStrict(tx.receivedAmount)}
                          {amountDiff !== 0 &&
                            ` (${amountDiff > 0 ? '+' : ''}${formatVndStrict(amountDiff)})`}
                        </div>
                      )}
                    </td>
                    <td className="p-3.5 whitespace-nowrap">
                      <span
                        className={`inline-block px-2.5 py-0.5 rounded-full text-[11px] font-bold border ${badge.badgeClass}`}
                      >
                        {badge.label}
                      </span>
                    </td>
                    <td className="p-3.5 text-[11px] text-outline whitespace-nowrap">
                      <div>Tạo: {formatDateTime(tx.createdAt)}</div>
                      {tx.paidAt && (
                        <div className="text-emerald-700">TT: {formatDateTime(tx.paidAt)}</div>
                      )}
                    </td>
                    <td className="p-3.5 text-right whitespace-nowrap">
                      {canApprove || canReject ? (
                        <div className="inline-flex items-center gap-1.5">
                          {canApprove && (
                            <button
                              type="button"
                              onClick={() => onOpenAction(tx, 'APPROVE')}
                              className="px-2.5 py-1 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-[11px]"
                            >
                              {tx.status === 'EXPIRED' ? 'Duyệt bổ sung' : 'Duyệt'}
                            </button>
                          )}
                          {canReject && (
                            <button
                              type="button"
                              onClick={() => onOpenAction(tx, 'REJECT')}
                              className="px-2.5 py-1 rounded-lg border border-rose-300 bg-rose-50 hover:bg-rose-100 text-rose-700 font-bold text-[11px]"
                            >
                              Từ chối
                            </button>
                          )}
                        </div>
                      ) : (
                        <span className="text-outline text-[11px]">Đã kết thúc</span>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <PaginationBar
        page={page}
        totalPages={totalPages}
        totalElements={totalElements}
        itemLabel="giao dịch"
        disabled={loading}
        onPageChange={onPageChange}
      />
    </div>
  );
};
