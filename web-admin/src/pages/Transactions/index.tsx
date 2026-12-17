import React, { useEffect, useState } from 'react';
import type { PackageSummaryItem, PageResult, TransactionItem } from '../../types/commerce';
import type { ExamItem } from '../../types/exam';
import {
  approveAdminTransaction,
  fetchAdminPackages,
  fetchAdminTransactions,
  fetchExams,
  rejectAdminTransaction
} from '../../services/api';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { getErrorMessage } from '../../utils/formatters';
import { useFeedback } from '../../components/common/useFeedback';
import { TransactionsTable } from './TransactionsTable';
import { TransactionActionModal } from './TransactionActionModal';
import { ManualEntitlementModal } from './ManualEntitlementModal';

const STATUS_TABS = [
  { key: 'ALL', label: 'Tất cả' },
  { key: 'PENDING', label: 'Chờ thanh toán' },
  { key: 'MANUAL_REVIEW', label: 'Chờ đối soát' },
  { key: 'COMPLETED', label: 'Thành công' },
  { key: 'FAILED', label: 'Thất bại / Đã hủy' },
  { key: 'EXPIRED', label: 'Hết hạn' },
  { key: 'REFUNDED', label: 'Đã hoàn tiền' }
] as const;

const EMPTY_PAGE: PageResult<TransactionItem> = {
  content: [],
  totalElements: 0,
  totalPages: 1,
  page: 0,
  size: 20
};

export const TransactionsPage: React.FC = () => {
  const { toast } = useFeedback();
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [page, setPage] = useState<number>(0);

  const [actionModal, setActionModal] = useState<{
    tx: TransactionItem;
    type: 'APPROVE' | 'REJECT';
  } | null>(null);
  const [actionNote, setActionNote] = useState<string>('');
  const [submittingAction, setSubmittingAction] = useState<boolean>(false);

  const [grantModalOpen, setGrantModalOpen] = useState<boolean>(false);
  const [exams, setExams] = useState<ExamItem[]>([]);
  const [packages, setPackages] = useState<PackageSummaryItem[]>([]);

  const {
    data: txPage,
    loading,
    error,
    reload: loadTransactions
  } = useAsyncResource<PageResult<TransactionItem>>(
    () => fetchAdminTransactions({ status: statusFilter, page, size: 20 }),
    [statusFilter, page],
    {
      initialData: EMPTY_PAGE,
      resetOnError: true,
      fallbackError: 'Không thể tải danh sách giao dịch.'
    }
  );

  useEffect(() => {
    let active = true;
    fetchExams({ size: 100 })
      .then((list) => {
        if (active) setExams(list);
      })
      .catch(() => {
        if (active) setExams([]);
      });
    fetchAdminPackages(0, 50)
      .then((res) => {
        if (active) setPackages(res.content);
      })
      .catch(() => {
        if (active) setPackages([]);
      });
    return () => {
      active = false;
    };
  }, []);

  const handleConfirmAction = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!actionModal) return;
    setSubmittingAction(true);
    try {
      if (actionModal.type === 'APPROVE') {
        await approveAdminTransaction(actionModal.tx.id, actionNote);
        toast(
          'success',
          `Đã duyệt giao dịch ${actionModal.tx.transactionCode} và cấp quyền cho thí sinh.`
        );
      } else {
        await rejectAdminTransaction(actionModal.tx.id, actionNote);
        toast('info', `Đã từ chối giao dịch ${actionModal.tx.transactionCode}.`);
      }
      setActionModal(null);
      setActionNote('');
      await loadTransactions();
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Thao tác đối soát thất bại.'));
    } finally {
      setSubmittingAction(false);
    }
  };

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-2xl font-black text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[28px]">payments</span>
            <span>Đơn hàng &amp; Đối soát VietQR</span>
          </h1>
          <p className="text-xs text-on-surface-variant mt-1">
            Kiểm tra giao dịch thanh toán, duyệt đối soát thủ công và cấp/thu hồi quyền truy cập đề
            thi (Quản trị cấp cao)
          </p>
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <button
            type="button"
            onClick={() => void loadTransactions()}
            disabled={loading}
            className="h-9 px-3.5 rounded-xl bg-surface-container hover:bg-surface-container-high text-on-surface text-xs font-bold flex items-center gap-1.5"
          >
            <span className={`material-symbols-outlined text-[16px] ${loading ? 'animate-spin' : ''}`}>
              refresh
            </span>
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

      <div className="p-4 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2 flex-wrap">
          {STATUS_TABS.map((tab) => (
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
          Tổng: <strong className="text-on-surface">{txPage.totalElements}</strong> giao dịch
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

      <TransactionsTable
        transactions={txPage.content}
        loading={loading}
        page={page}
        totalPages={Math.max(1, txPage.totalPages)}
        totalElements={txPage.totalElements}
        onPageChange={setPage}
        onOpenAction={(tx, type) => {
          setActionNote('');
          setActionModal({ tx, type });
        }}
      />

      <TransactionActionModal
        actionModal={actionModal}
        actionNote={actionNote}
        submittingAction={submittingAction}
        onActionNoteChange={setActionNote}
        onClose={() => setActionModal(null)}
        onSubmit={(e) => void handleConfirmAction(e)}
      />

      <ManualEntitlementModal
        isOpen={grantModalOpen}
        exams={exams}
        packages={packages}
        onClose={() => setGrantModalOpen(false)}
        onEntitlementChanged={loadTransactions}
      />
    </div>
  );
};
