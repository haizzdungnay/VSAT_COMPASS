import React, { useCallback, useEffect, useState } from 'react';
import type { PackageSummaryItem, TransactionItem, UserExamAccessItem } from '../../types/commerce';
import type { ExamItem } from '../../types/exam';
import {
  approveAdminTransaction,
  fetchAdminPackages,
  fetchAdminTransactions,
  fetchExams,
  fetchUserEntitlements,
  grantAdminEntitlement,
  rejectAdminTransaction,
  revokeAdminEntitlement
} from '../../services/api';
import { formatTransactionStatusVi, formatVndStrict } from '../../utils/cbt';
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

export const TransactionsPage: React.FC = () => {
  const { toast } = useFeedback();
  const [transactions, setTransactions] = useState<TransactionItem[]>([]);
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [page, setPage] = useState<number>(0);
  const [totalPages, setTotalPages] = useState<number>(1);
  const [totalElements, setTotalElements] = useState<number>(0);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  // Approve / Reject modal
  const [actionModal, setActionModal] = useState<{
    tx: TransactionItem;
    type: 'APPROVE' | 'REJECT';
  } | null>(null);
  const [actionNote, setActionNote] = useState<string>('');
  const [submittingAction, setSubmittingAction] = useState<boolean>(false);

  // Manual Grant / Revoke modal
  const [grantModalOpen, setGrantModalOpen] = useState<boolean>(false);
  const [grantUserId, setGrantUserId] = useState<string>('');
  const [grantMode, setGrantMode] = useState<'EXAM' | 'PACKAGE'>('PACKAGE');
  const [grantExamId, setGrantExamId] = useState<string>('');
  const [grantPackageId, setGrantPackageId] = useState<string>('');
  const [grantDurationDays, setGrantDurationDays] = useState<string>('90');
  const [grantNote, setGrantNote] = useState<string>('');
  const [granting, setGranting] = useState<boolean>(false);

  // User entitlements lookup inside modal
  const [lookupAccess, setLookupAccess] = useState<UserExamAccessItem[]>([]);
  const [loadingLookup, setLoadingLookup] = useState<boolean>(false);
  const [exams, setExams] = useState<ExamItem[]>([]);
  const [packages, setPackages] = useState<PackageSummaryItem[]>([]);

  const loadTransactions = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetchAdminTransactions({
        status: statusFilter,
        page,
        size: 20
      });
      setTransactions(res.content);
      setTotalPages(Math.max(1, res.totalPages));
      setTotalElements(res.totalElements);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Không thể tải danh sách giao dịch.');
      setTransactions([]);
    } finally {
      setLoading(false);
    }
  }, [statusFilter, page]);

  useEffect(() => {
    let cancelled = false;
    Promise.resolve()
      .then(() => {
        if (!cancelled) {
          setLoading(true);
          setError(null);
        }
        return fetchAdminTransactions({
          status: statusFilter,
          page,
          size: 20
        });
      })
      .then((res) => {
        if (cancelled) return;
        setTransactions(res.content);
        setTotalPages(Math.max(1, res.totalPages));
        setTotalElements(res.totalElements);
        setError(null);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setError(err instanceof Error ? err.message : 'Không thể tải danh sách giao dịch.');
        setTransactions([]);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [statusFilter, page]);

  useEffect(() => {
    if (!actionModal && !grantModalOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (actionModal && !submittingAction) {
          setActionModal(null);
        } else if (grantModalOpen && !granting) {
          setGrantModalOpen(false);
        }
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [actionModal, submittingAction, grantModalOpen, granting]);

  useEffect(() => {
    fetchExams({ size: 100 }).then(setExams).catch(() => {});
    fetchAdminPackages(0, 50).then((p) => setPackages(p.content)).catch(() => {});
  }, []);

  const handleConfirmAction = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!actionModal) return;
    setSubmittingAction(true);
    try {
      if (actionModal.type === 'APPROVE') {
        await approveAdminTransaction(actionModal.tx.id, actionNote);
        toast('success', `Đã duyệt giao dịch ${actionModal.tx.transactionCode} và cấp quyền cho thí sinh.`);
      } else {
        await rejectAdminTransaction(actionModal.tx.id, actionNote);
        toast('info', `Đã từ chối giao dịch ${actionModal.tx.transactionCode}.`);
      }
      setActionModal(null);
      setActionNote('');
      await loadTransactions();
    } catch (err: unknown) {
      toast('error', err instanceof Error ? err.message : 'Thao tác đối soát thất bại.');
    } finally {
      setSubmittingAction(false);
    }
  };

  const handleLookupUserAccess = async () => {
    const uid = Number(grantUserId);
    if (!Number.isFinite(uid) || uid <= 0) {
      toast('warning', 'Vui lòng nhập User ID hợp lệ.');
      return;
    }
    setLoadingLookup(true);
    try {
      const list = await fetchUserEntitlements(uid);
      setLookupAccess(list);
    } catch (err: unknown) {
      toast('error', err instanceof Error ? err.message : 'Không thể tra cứu quyền của người dùng.');
      setLookupAccess([]);
    } finally {
      setLoadingLookup(false);
    }
  };

  const handleGrantSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const uid = Number(grantUserId);
    if (!Number.isFinite(uid) || uid <= 0) {
      toast('warning', 'Vui lòng nhập User ID hợp lệ.');
      return;
    }
    if (grantMode === 'EXAM' && !grantExamId) {
      toast('warning', 'Vui lòng chọn đề thi cần cấp quyền.');
      return;
    }
    if (grantMode === 'PACKAGE' && !grantPackageId) {
      toast('warning', 'Vui lòng chọn gói ôn thi cần cấp quyền.');
      return;
    }

    setGranting(true);
    try {
      await grantAdminEntitlement({
        userId: uid,
        examId: grantMode === 'EXAM' ? Number(grantExamId) : undefined,
        packageId: grantMode === 'PACKAGE' ? Number(grantPackageId) : undefined,
        durationDays: grantDurationDays ? Number(grantDurationDays) : undefined,
        note: grantNote.trim() || undefined
      });
      toast('success', `Đã cấp quyền truy cập cho người dùng #${uid}.`);
      await handleLookupUserAccess();
      await loadTransactions();
    } catch (err: unknown) {
      toast('error', err instanceof Error ? err.message : 'Cấp quyền thủ công thất bại.');
    } finally {
      setGranting(false);
    }
  };

  const handleRevoke = async (userId: number, examId: number) => {
    try {
      await revokeAdminEntitlement({ userId, examId });
      toast('info', `Đã thu hồi quyền truy cập đề #${examId} của user #${userId}.`);
      await handleLookupUserAccess();
    } catch (err: unknown) {
      toast('error', err instanceof Error ? err.message : 'Thu hồi quyền thất bại.');
    }
  };

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-2xl font-black text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[28px]">payments</span>
            <span>Đơn hàng &amp; Đối soát VietQR</span>
          </h1>
          <p className="text-xs text-on-surface-variant mt-1">
            Kiểm tra giao dịch thanh toán, duyệt đối soát thủ công và cấp/thu hồi quyền truy cập đề thi (Quản trị cấp cao)
          </p>
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <button
            type="button"
            onClick={() => void loadTransactions()}
            disabled={loading}
            className="h-9 px-3.5 rounded-xl bg-surface-container hover:bg-surface-container-high text-on-surface text-xs font-bold flex items-center gap-1.5"
          >
            <span className={`material-symbols-outlined text-[16px] ${loading ? 'animate-spin' : ''}`}>refresh</span>
            <span>Làm mới</span>
          </button>
          <button
            type="button"
            onClick={() => setGrantModalOpen(true)}
            className="h-9 px-4 rounded-xl bg-primary hover:bg-primary/90 text-on-primary text-xs font-bold flex items-center gap-1.5 shadow-sm"
          >
            <span className="material-symbols-outlined text-[18px]">vpn_key</span>
            <span>Cấp / Thu hồi quyền</span>
          </button>
        </div>
      </div>

      {/* Filters */}
      <div className="p-4 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2 flex-wrap">
          {[
            { key: 'ALL', label: 'Tất cả' },
            { key: 'PENDING', label: 'Chờ thanh toán' },
            { key: 'MANUAL_REVIEW', label: 'Chờ đối soát' },
            { key: 'COMPLETED', label: 'Thành công' },
            { key: 'FAILED', label: 'Thất bại / Đã hủy' },
            { key: 'EXPIRED', label: 'Hết hạn' },
            { key: 'REFUNDED', label: 'Đã hoàn tiền' }
          ].map((tab) => (
            <button
              key={tab.key}
              type="button"
              onClick={() => {
                setStatusFilter(tab.key);
                setPage(0);
              }}
              className={`px-3 py-1.5 rounded-xl text-xs font-bold transition-colors ${
                statusFilter === tab.key
                  ? 'bg-primary text-on-primary shadow-sm'
                  : 'bg-surface-container-low text-on-surface-variant hover:bg-surface-container'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>
        <span className="text-xs text-outline font-medium">
          Tổng: <strong className="text-on-surface">{totalElements}</strong> giao dịch
        </span>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-xs font-semibold flex items-center justify-between gap-3">
          <span>{error}</span>
          <button
            type="button"
            onClick={() => void loadTransactions()}
            className="px-3 py-1 rounded-lg bg-rose-600 text-white font-bold"
          >
            Thử lại
          </button>
        </div>
      )}

      {/* Transactions Table */}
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
                  const hasReceivedAmount = tx.receivedAmount !== null && tx.receivedAmount !== undefined;
                  const amountDiff = hasReceivedAmount ? Number(tx.receivedAmount) - Number(tx.amount) : 0;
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
                          {tx.description || `${tx.transactionType} ${tx.packageId ? `Gói #${tx.packageId}` : tx.examId ? `Đề #${tx.examId}` : ''}`}
                        </div>
                        <div className="text-[11px] text-outline">
                          {tx.paymentMethod || 'VIETQR'} {tx.providerTxId ? `· Ref: ${tx.providerTxId}` : ''}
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
                            {amountDiff !== 0 && ` (${amountDiff > 0 ? '+' : ''}${formatVndStrict(amountDiff)})`}
                          </div>
                        )}
                      </td>
                      <td className="p-3.5 whitespace-nowrap">
                        <span className={`inline-block px-2.5 py-0.5 rounded-full text-[11px] font-bold border ${badge.badgeClass}`}>
                          {badge.label}
                        </span>
                      </td>
                      <td className="p-3.5 text-[11px] text-outline whitespace-nowrap">
                        <div>Tạo: {formatDateTime(tx.createdAt)}</div>
                        {tx.paidAt && <div className="text-emerald-700">TT: {formatDateTime(tx.paidAt)}</div>}
                      </td>
                      <td className="p-3.5 text-right whitespace-nowrap">
                        {canApprove || canReject ? (
                          <div className="inline-flex items-center gap-1.5">
                            {canApprove && (
                              <button
                                type="button"
                                onClick={() => {
                                  setActionNote('');
                                  setActionModal({ tx, type: 'APPROVE' });
                                }}
                                className="px-2.5 py-1 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-[11px]"
                              >
                                {tx.status === 'EXPIRED' ? 'Duyệt bổ sung' : 'Duyệt'}
                              </button>
                            )}
                            {canReject && (
                              <button
                                type="button"
                                onClick={() => {
                                  setActionNote('');
                                  setActionModal({ tx, type: 'REJECT' });
                                }}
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

        {totalPages > 1 && (
          <div className="p-4 border-t border-outline-variant/20 flex items-center justify-between text-xs">
            <span className="text-outline">Trang {page + 1} / {totalPages}</span>
            <div className="flex gap-2">
              <button
                type="button"
                disabled={page === 0 || loading}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="px-3 py-1.5 rounded-lg bg-surface-container-high disabled:opacity-40 font-bold"
              >
                Trang trước
              </button>
              <button
                type="button"
                disabled={page + 1 >= totalPages || loading}
                onClick={() => setPage((p) => p + 1)}
                className="px-3 py-1.5 rounded-lg bg-surface-container-high disabled:opacity-40 font-bold"
              >
                Trang sau
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Approve / Reject Reason Modal */}
      {actionModal && (
        <div
          className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4"
          onClick={(e) => {
            if (e.target === e.currentTarget && !submittingAction) setActionModal(null);
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="tx-action-modal-title"
            className="bg-surface-container-lowest w-full max-w-md rounded-2xl border border-outline-variant/40 shadow-2xl overflow-hidden"
          >
            <div className="p-5 border-b border-outline-variant/20 bg-surface-container-low/50">
              <h3 id="tx-action-modal-title" className="font-bold text-base text-on-surface">
                {actionModal.type === 'APPROVE'
                  ? 'Xác nhận duyệt giao dịch thủ công'
                  : 'Xác nhận từ chối giao dịch'}
              </h3>
              <p className="text-xs text-outline mt-1">
                Mã đơn: <strong className="font-mono text-primary">{actionModal.tx.transactionCode}</strong> · Cần thu: {formatVndStrict(actionModal.tx.amount)}
                {actionModal.tx.receivedAmount !== null && actionModal.tx.receivedAmount !== undefined && (
                  <> · <strong className="text-amber-700">Thực nhận: {formatVndStrict(actionModal.tx.receivedAmount)}</strong></>
                )}
              </p>
            </div>
            <form onSubmit={handleConfirmAction} className="p-5 space-y-4 text-xs">
              <div className="space-y-1.5">
                <label className="font-bold text-on-surface">
                  Ghi chú đối soát ({actionModal.type === 'REJECT' ? 'khuyến nghị nhập lý do' : 'tùy chọn'})
                </label>
                <textarea
                  rows={3}
                  value={actionNote}
                  onChange={(e) => setActionNote(e.target.value)}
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
                  onClick={() => setActionModal(null)}
                  className="px-4 py-2 rounded-xl border border-outline-variant/40 text-outline font-bold"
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
          </div>
        </div>
      )}

      {/* Manual Grant & Revoke Access Modal */}
      {grantModalOpen && (
        <div
          className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4 overflow-y-auto"
          onClick={(e) => {
            if (e.target === e.currentTarget && !granting) setGrantModalOpen(false);
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="tx-grant-modal-title"
            className="bg-surface-container-lowest w-full max-w-2xl rounded-2xl border border-outline-variant/40 shadow-2xl overflow-hidden max-h-[90vh] flex flex-col"
          >
            <div className="p-5 border-b border-outline-variant/20 bg-surface-container-low/50 flex items-center justify-between">
              <h3 id="tx-grant-modal-title" className="font-bold text-base text-on-surface">
                Cấp / Thu hồi quyền truy cập đề thi thủ công
              </h3>
              <button
                type="button"
                onClick={() => setGrantModalOpen(false)}
                aria-label="Đóng cửa sổ cấp quyền"
                className="text-outline hover:text-on-surface"
              >
                <span className="material-symbols-outlined">close</span>
              </button>
            </div>

            <div className="p-5 overflow-y-auto space-y-5 text-xs">
              <form onSubmit={handleGrantSubmit} className="space-y-4">
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 items-end">
                  <div className="space-y-1 sm:col-span-2">
                    <label className="font-bold text-on-surface">User ID học sinh *</label>
                    <input
                      type="number"
                      min={1}
                      value={grantUserId}
                      onChange={(e) => setGrantUserId(e.target.value)}
                      placeholder="Nhập ID người dùng (VD: 4)"
                      required
                      className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
                    />
                  </div>
                  <button
                    type="button"
                    onClick={() => void handleLookupUserAccess()}
                    disabled={loadingLookup}
                    className="h-9 px-3 rounded-lg bg-surface-container-high hover:bg-surface-container-highest text-on-surface font-bold"
                  >
                    {loadingLookup ? 'Đang tra cứu...' : 'Tra cứu quyền hiện tại'}
                  </button>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div className="space-y-1">
                    <label className="font-bold text-on-surface">Hình thức cấp quyền</label>
                    <select
                      value={grantMode}
                      onChange={(e) => setGrantMode(e.target.value as 'EXAM' | 'PACKAGE')}
                      className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
                    >
                      <option value="PACKAGE">Cấp theo Gói ôn thi</option>
                      <option value="EXAM">Cấp theo Đề thi lẻ</option>
                    </select>
                  </div>

                  {grantMode === 'PACKAGE' ? (
                    <div className="space-y-1">
                      <label className="font-bold text-on-surface">Chọn Gói ôn thi *</label>
                      <select
                        value={grantPackageId}
                        onChange={(e) => setGrantPackageId(e.target.value)}
                        className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
                      >
                        <option value="">-- Chọn gói --</option>
                        {packages.map((p) => (
                          <option key={p.id} value={p.id}>
                            {p.name} ({p.code})
                          </option>
                        ))}
                      </select>
                    </div>
                  ) : (
                    <div className="space-y-1">
                      <label className="font-bold text-on-surface">Chọn Đề thi *</label>
                      <select
                        value={grantExamId}
                        onChange={(e) => setGrantExamId(e.target.value)}
                        className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
                      >
                        <option value="">-- Chọn đề thi --</option>
                        {exams.map((ex) => (
                          <option key={ex.id} value={ex.id}>
                            {ex.title} ({ex.examCode})
                          </option>
                        ))}
                      </select>
                    </div>
                  )}
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div className="space-y-1">
                    <label className="font-bold text-on-surface">Thời hạn hiệu lực (ngày)</label>
                    <input
                      type="number"
                      min={1}
                      value={grantDurationDays}
                      onChange={(e) => setGrantDurationDays(e.target.value)}
                      className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
                    />
                  </div>
                  <div className="space-y-1">
                    <label className="font-bold text-on-surface">Ghi chú cấp quyền</label>
                    <input
                      type="text"
                      value={grantNote}
                      onChange={(e) => setGrantNote(e.target.value)}
                      placeholder="VD: Học bổng / Hỗ trợ chuyển khoản..."
                      className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
                    />
                  </div>
                </div>

                <div className="flex justify-end">
                  <button
                    type="submit"
                    disabled={granting}
                    className="px-5 py-2 rounded-xl bg-primary text-on-primary font-bold hover:bg-primary/90 disabled:opacity-50"
                  >
                    {granting ? 'Đang cấp quyền...' : 'Cấp quyền ngay'}
                  </button>
                </div>
              </form>

              {/* Current Entitlements of user */}
              <div className="space-y-2 pt-3 border-t border-outline-variant/20">
                <div className="font-bold text-on-surface">
                  Danh sách đề thi người dùng đang sở hữu ({lookupAccess.length})
                </div>
                {lookupAccess.length === 0 ? (
                  <p className="text-outline">Nhập User ID và nhấn &ldquo;Tra cứu quyền hiện tại&rdquo; để xem hoặc thu hồi.</p>
                ) : (
                  <div className="divide-y divide-outline-variant/20 rounded-xl border border-outline-variant/30 max-h-52 overflow-y-auto">
                    {lookupAccess.map((acc) => (
                      <div key={acc.id} className="p-3 flex items-center justify-between gap-2">
                        <div className="min-w-0">
                          <div className="font-semibold text-on-surface truncate">
                            {acc.examTitle || `Đề #${acc.examId}`} ({acc.examCode || acc.examId})
                          </div>
                          <div className="text-[11px] text-outline">
                            {acc.active ? 'Đang hiệu lực' : 'Đã thu hồi/hết hạn'} · Cấp lúc: {formatDateTime(acc.grantedAt)}
                          </div>
                        </div>
                        {acc.active && (
                          <button
                            type="button"
                            onClick={() => void handleRevoke(acc.userId, acc.examId)}
                            className="px-2.5 py-1 rounded-lg border border-rose-300 text-rose-700 hover:bg-rose-50 font-bold text-[11px] flex-shrink-0"
                          >
                            Thu hồi
                          </button>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
