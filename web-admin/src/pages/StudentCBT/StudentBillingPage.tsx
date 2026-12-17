import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import type { TransactionItem, UserExamAccessItem } from '../../types/commerce';
import {
  cancelPaymentOrder,
  fetchMyEntitlements,
  fetchMyTransactions
} from '../../services/api';
import {
  formatTransactionStatusVi,
  formatVndStrict
} from '../../utils/cbt';
import { VietQrCheckoutModal, type VietQrCheckoutTarget } from './VietQrCheckoutModal';
import { useFeedback } from '../../components/common/useFeedback';

function formatDateTime(iso?: string | null): string {
  if (!iso) return '—';
  try {
    return new Date(iso).toLocaleString('vi-VN', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    });
  } catch {
    return iso;
  }
}

export const StudentBillingPage: React.FC = () => {
  const { toast, confirm } = useFeedback();
  const [entitlements, setEntitlements] = useState<UserExamAccessItem[]>([]);
  const [transactions, setTransactions] = useState<TransactionItem[]>([]);
  const [page, setPage] = useState<number>(0);
  const [totalPages, setTotalPages] = useState<number>(1);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);
  const [cancellingCode, setCancellingCode] = useState<string | null>(null);
  const [checkoutTarget, setCheckoutTarget] = useState<VietQrCheckoutTarget | null>(null);

  const loadBilling = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [accessList, txPage] = await Promise.all([
        fetchMyEntitlements(),
        fetchMyTransactions(page, 15)
      ]);
      setEntitlements(accessList);
      setTransactions(txPage.content);
      setTotalPages(Math.max(1, txPage.totalPages));
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Không thể tải dữ liệu giao dịch và quyền truy cập.');
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    let cancelled = false;
    Promise.resolve()
      .then(() => {
        if (!cancelled) {
          setLoading(true);
          setError(null);
        }
        return Promise.all([
          fetchMyEntitlements(),
          fetchMyTransactions(page, 15)
        ]);
      })
      .then(([accessList, txPage]) => {
        if (cancelled) return;
        setEntitlements(accessList);
        setTransactions(txPage.content);
        setTotalPages(Math.max(1, txPage.totalPages));
        setError(null);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setError(err instanceof Error ? err.message : 'Không thể tải dữ liệu giao dịch và quyền truy cập.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [page]);

  const handleCancelPending = async (tx: TransactionItem) => {
    const ok = await confirm({
      title: 'Hủy đơn hàng đang chờ',
      message: `Bạn có chắc muốn hủy đơn ${tx.transactionCode}? Nếu bạn đã chuyển khoản, đừng hủy mà hãy liên hệ hỗ trợ.`,
      confirmText: 'Hủy đơn',
      danger: true
    });
    if (!ok) return;

    setCancellingCode(tx.transactionCode);
    try {
      await cancelPaymentOrder(tx.transactionCode);
      toast('info', `Đã hủy đơn hàng ${tx.transactionCode}.`);
      await loadBilling();
    } catch (err: unknown) {
      toast('error', err instanceof Error ? err.message : 'Không thể hủy đơn hàng.');
    } finally {
      setCancellingCode(null);
    }
  };

  return (
    <div className="p-margin max-w-6xl mx-auto space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="text-2xl font-black text-on-surface tracking-tight flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[28px]">receipt_long</span>
            <span>Đề đã mở khóa &amp; Lịch sử giao dịch</span>
          </h1>
          <p className="text-xs text-on-surface-variant mt-1">
            Theo dõi các đề thi trả phí bạn đã sở hữu và trạng thái đối soát chuyển khoản VietQR
          </p>
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <button
            type="button"
            onClick={() => void loadBilling()}
            disabled={loading}
            className="px-3.5 py-2 rounded-xl bg-surface-container hover:bg-surface-container-high text-on-surface text-xs font-bold flex items-center gap-1.5"
          >
            <span className={`material-symbols-outlined text-[16px] ${loading ? 'animate-spin' : ''}`}>refresh</span>
            <span>Làm mới</span>
          </button>
          <Link
            to="/student/pricing"
            className="px-4 py-2 rounded-xl bg-primary text-on-primary hover:bg-primary/90 text-xs font-bold flex items-center gap-1.5 shadow-sm"
          >
            <span className="material-symbols-outlined text-[16px]">workspace_premium</span>
            <span>Xem gói ôn thi</span>
          </Link>
        </div>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-xs font-semibold flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-rose-600">error</span>
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={() => void loadBilling()}
            className="px-3 py-1 rounded-lg bg-rose-600 text-white font-bold"
          >
            Thử lại
          </button>
        </div>
      )}

      {/* Section 1: Owned Exam Entitlements */}
      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="font-headline-sm font-bold text-base text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-emerald-600 text-[20px]">lock_open</span>
            <span>Đề thi đã mở khóa ({entitlements.length})</span>
          </h2>
          <Link to="/student/lobby" className="text-xs font-bold text-primary hover:underline">
            Vào Cổng thi CBT →
          </Link>
        </div>

        {loading ? (
          <div className="p-8 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 text-center text-outline text-xs">
            Đang tải danh sách quyền truy cập...
          </div>
        ) : entitlements.length === 0 ? (
          <div className="p-8 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 text-center space-y-2">
            <span className="material-symbols-outlined text-3xl text-outline">inventory_2</span>
            <p className="text-sm font-semibold text-on-surface">Bạn chưa mở khóa đề thi trả phí nào</p>
            <p className="text-xs text-on-surface-variant">
              Khám phá các gói đề thi chuẩn V-SAT 2026 để mở khóa toàn bộ kho đề luyện tập và trợ lý AI.
            </p>
          </div>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            {entitlements.map((item) => (
              <div
                key={item.id}
                className="p-4 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 shadow-sm flex flex-col justify-between gap-3"
              >
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-[11px] font-bold text-primary">
                      {item.examCode || `EXAM #${item.examId}`}
                    </span>
                    <span
                      className={`text-[10px] font-bold px-2 py-0.5 rounded-full ${
                        item.active
                          ? 'bg-emerald-100 text-emerald-800'
                          : 'bg-slate-100 text-slate-600'
                      }`}
                    >
                      {item.active ? 'Đang hiệu lực' : 'Hết hiệu lực'}
                    </span>
                  </div>
                  <div className="font-bold text-sm text-on-surface line-clamp-2">
                    {item.examTitle || `Đề thi #${item.examId}`}
                  </div>
                  <div className="text-[11px] text-outline space-y-0.5">
                    <div>Kích hoạt: {formatDateTime(item.grantedAt)}</div>
                    <div>Hết hạn: {item.expiresAt ? formatDateTime(item.expiresAt) : 'Trọn đời'}</div>
                    {item.maxAttempts && (
                      <div>
                        Lượt làm bài: {item.usedAttempts ?? 0}/{item.maxAttempts}
                      </div>
                    )}
                  </div>
                </div>
                <Link
                  to="/student/lobby"
                  className="w-full py-2 rounded-xl bg-primary/10 hover:bg-primary/20 text-primary text-xs font-bold text-center transition-colors"
                >
                  Vào phòng thi ngay
                </Link>
              </div>
            ))}
          </div>
        )}
      </section>

      {/* Section 2: Transaction History Table */}
      <section className="rounded-2xl bg-surface-container-lowest border border-outline-variant/30 shadow-sm overflow-hidden">
        <div className="p-4 border-b border-outline-variant/20 bg-surface-container-low/40 flex items-center justify-between">
          <h2 className="font-headline-sm font-bold text-base text-on-surface">
            Lịch sử giao dịch VietQR
          </h2>
          <span className="text-xs text-outline">Trang {page + 1} / {totalPages}</span>
        </div>

        {loading ? (
          <div className="p-10 text-center text-outline text-xs">Đang tải lịch sử giao dịch...</div>
        ) : transactions.length === 0 ? (
          <div className="p-10 text-center text-outline text-xs">
            Chưa có giao dịch thanh toán nào được ghi nhận.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs border-collapse">
              <thead>
                <tr className="border-b border-outline-variant/20 bg-surface-container-low text-[11px] font-bold text-outline uppercase">
                  <th className="p-3.5">Mã giao dịch</th>
                  <th className="p-3.5">Nội dung</th>
                  <th className="p-3.5">Số tiền</th>
                  <th className="p-3.5">Trạng thái</th>
                  <th className="p-3.5">Thời gian tạo</th>
                  <th className="p-3.5 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-outline-variant/15">
                {transactions.map((tx) => {
                  const statusBadge = formatTransactionStatusVi(tx.status);
                  const isPending = tx.status === 'PENDING';
                  return (
                    <tr key={tx.id} className="hover:bg-surface-container-low/40">
                      <td className="p-3.5 font-mono font-bold text-primary whitespace-nowrap">
                        {tx.transactionCode}
                      </td>
                      <td className="p-3.5 max-w-xs">
                        <div className="font-semibold text-on-surface line-clamp-2">
                          {tx.description || (tx.packageId ? `Gói ôn thi #${tx.packageId}` : `Đề thi #${tx.examId}`)}
                        </div>
                        <div className="text-[11px] text-outline">
                          {tx.paymentMethod || 'VIETQR'} {tx.provider ? `· ${tx.provider}` : ''}
                        </div>
                      </td>
                      <td className="p-3.5 font-mono font-bold text-on-surface whitespace-nowrap">
                        {formatVndStrict(tx.amount)}
                      </td>
                      <td className="p-3.5 whitespace-nowrap">
                        <span className={`inline-block px-2.5 py-0.5 rounded-full text-[11px] font-bold border ${statusBadge.badgeClass}`}>
                          {statusBadge.label}
                        </span>
                      </td>
                      <td className="p-3.5 text-outline whitespace-nowrap">
                        {formatDateTime(tx.createdAt)}
                      </td>
                      <td className="p-3.5 text-right whitespace-nowrap">
                        {isPending ? (
                          <div className="inline-flex items-center gap-1.5">
                            <button
                              type="button"
                              onClick={() =>
                                setCheckoutTarget({
                                  type: 'EXISTING_ORDER',
                                  orderCode: tx.transactionCode,
                                  title: tx.description || tx.transactionCode
                                })
                              }
                              className="px-2.5 py-1 rounded-lg bg-primary text-on-primary font-bold text-[11px] hover:bg-primary/90"
                            >
                              Mở mã QR
                            </button>
                            <button
                              type="button"
                              disabled={cancellingCode === tx.transactionCode}
                              onClick={() => void handleCancelPending(tx)}
                              className="px-2.5 py-1 rounded-lg border border-rose-300 text-rose-700 hover:bg-rose-50 font-bold text-[11px] disabled:opacity-50"
                            >
                              {cancellingCode === tx.transactionCode ? 'Đang hủy...' : 'Hủy'}
                            </button>
                          </div>
                        ) : (
                          <span className="text-outline text-[11px]">
                            {tx.paidAt ? `Thanh toán: ${formatDateTime(tx.paidAt)}` : '—'}
                          </span>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}

        {totalPages > 1 && (
          <div className="p-4 border-t border-outline-variant/20 flex items-center justify-between text-xs">
            <span className="text-outline">Trang {page + 1} / {totalPages}</span>
            <div className="flex gap-2">
              <button
                type="button"
                disabled={page === 0 || loading}
                onClick={() => {
                  setLoading(true);
                  setPage((p) => Math.max(0, p - 1));
                }}
                className="px-3 py-1.5 rounded-lg bg-surface-container-high disabled:opacity-40 font-bold"
              >
                Trang trước
              </button>
              <button
                type="button"
                disabled={page + 1 >= totalPages || loading}
                onClick={() => {
                  setLoading(true);
                  setPage((p) => p + 1);
                }}
                className="px-3 py-1.5 rounded-lg bg-surface-container-high disabled:opacity-40 font-bold"
              >
                Trang sau
              </button>
            </div>
          </div>
        )}
      </section>

      <VietQrCheckoutModal
        isOpen={Boolean(checkoutTarget)}
        target={checkoutTarget}
        onClose={() => setCheckoutTarget(null)}
        onPaymentSuccess={() => {
          void loadBilling();
        }}
      />
    </div>
  );
};
