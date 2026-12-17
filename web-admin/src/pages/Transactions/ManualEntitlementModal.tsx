import React, { useState } from 'react';
import type { PackageSummaryItem, UserExamAccessItem } from '../../types/commerce';
import type { ExamItem } from '../../types/exam';
import {
  fetchUserEntitlements,
  grantAdminEntitlement,
  revokeAdminEntitlement
} from '../../services/api';
import { formatDateTime, getErrorMessage } from '../../utils/formatters';
import { ModalShell } from '../../components/common/ModalShell';
import { useFeedback } from '../../components/common/useFeedback';

export interface ManualEntitlementModalProps {
  isOpen: boolean;
  exams: ExamItem[];
  packages: PackageSummaryItem[];
  onClose: () => void;
  onEntitlementChanged: () => Promise<void>;
}

export const ManualEntitlementModal: React.FC<ManualEntitlementModalProps> = ({
  isOpen,
  exams,
  packages,
  onClose,
  onEntitlementChanged
}) => {
  const { toast } = useFeedback();
  const [grantUserId, setGrantUserId] = useState<string>('');
  const [grantMode, setGrantMode] = useState<'EXAM' | 'PACKAGE'>('PACKAGE');
  const [grantExamId, setGrantExamId] = useState<string>('');
  const [grantPackageId, setGrantPackageId] = useState<string>('');
  const [grantDurationDays, setGrantDurationDays] = useState<string>('90');
  const [grantNote, setGrantNote] = useState<string>('');
  const [granting, setGranting] = useState<boolean>(false);
  const [lookupAccess, setLookupAccess] = useState<UserExamAccessItem[]>([]);
  const [loadingLookup, setLoadingLookup] = useState<boolean>(false);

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
      toast('error', getErrorMessage(err, 'Không thể tra cứu quyền của người dùng.'));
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
      await onEntitlementChanged();
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Cấp quyền thủ công thất bại.'));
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
      toast('error', getErrorMessage(err, 'Thu hồi quyền thất bại.'));
    }
  };

  const header = (
    <div className="p-5 border-b border-outline-variant/20 bg-surface-container-low/50 flex items-center justify-between">
      <h3 id="tx-grant-modal-title" className="font-bold text-base text-on-surface">
        Cấp / Thu hồi quyền truy cập đề thi thủ công
      </h3>
      <button
        type="button"
        onClick={onClose}
        disabled={granting}
        aria-label="Đóng cửa sổ cấp quyền"
        className="text-outline hover:text-on-surface disabled:opacity-50"
      >
        <span className="material-symbols-outlined">close</span>
      </button>
    </div>
  );

  return (
    <ModalShell
      isOpen={isOpen}
      onClose={onClose}
      disableClose={granting}
      maxWidthClass="max-w-2xl"
      backdropClassName="overflow-y-auto"
      panelClassName="max-h-[90vh] flex flex-col"
      ariaLabelledBy="tx-grant-modal-title"
      header={header}
    >
      <div className="p-5 overflow-y-auto space-y-5 text-xs">
        <form onSubmit={(e) => void handleGrantSubmit(e)} className="space-y-4">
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

        <div className="space-y-2 pt-3 border-t border-outline-variant/20">
          <div className="font-bold text-on-surface">
            Danh sách đề thi người dùng đang sở hữu ({lookupAccess.length})
          </div>
          {lookupAccess.length === 0 ? (
            <p className="text-outline">
              Nhập User ID và nhấn &ldquo;Tra cứu quyền hiện tại&rdquo; để xem hoặc thu hồi.
            </p>
          ) : (
            <div className="divide-y divide-outline-variant/20 rounded-xl border border-outline-variant/30 max-h-52 overflow-y-auto">
              {lookupAccess.map((acc) => (
                <div key={acc.id} className="p-3 flex items-center justify-between gap-2">
                  <div className="min-w-0">
                    <div className="font-semibold text-on-surface truncate">
                      {acc.examTitle || `Đề #${acc.examId}`} ({acc.examCode || acc.examId})
                    </div>
                    <div className="text-[11px] text-outline">
                      {acc.active ? 'Đang hiệu lực' : 'Đã thu hồi/hết hạn'} · Cấp lúc:{' '}
                      {formatDateTime(acc.grantedAt)}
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
    </ModalShell>
  );
};
