import React, { useState } from 'react';
import { deleteMyAccount } from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';
import { useFeedback } from '../../components/common/useFeedback';

export interface DeleteAccountDangerZoneProps {
  hasGoogleLinked: boolean;
  onAccountDeleted?: () => void;
}

export const DeleteAccountDangerZone: React.FC<DeleteAccountDangerZoneProps> = ({
  hasGoogleLinked,
  onAccountDeleted
}) => {
  const { toast, confirm } = useFeedback();
  const [deletePassword, setDeletePassword] = useState<string>('');
  const [deletingAccount, setDeletingAccount] = useState<boolean>(false);

  const handleDeleteAccount = async () => {
    const ok = await confirm({
      title: 'Xác nhận xóa tài khoản',
      message:
        'Hành động này sẽ vô hiệu hóa và xóa quyền truy cập tài khoản hiện tại trên V-SAT Compass. Bạn có chắc chắn muốn tiếp tục?',
      confirmText: 'Xóa tài khoản',
      cancelText: 'Hủy',
      danger: true
    });
    if (!ok) return;

    setDeletingAccount(true);
    try {
      await deleteMyAccount({ password: deletePassword.trim() || undefined });
      toast('info', 'Tài khoản đã được xóa. Đang đăng xuất...');
      onAccountDeleted?.();
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Không thể xóa tài khoản.'));
    } finally {
      setDeletingAccount(false);
    }
  };

  return (
    <div className="p-6 rounded-2xl bg-rose-50/40 border border-rose-200/80 space-y-4">
      <div className="space-y-1">
        <div className="flex items-center gap-2 flex-wrap">
          <div className="text-base font-bold text-rose-800">Vùng nguy hiểm — Xóa tài khoản</div>
          {hasGoogleLinked && (
            <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-white border border-rose-200 text-rose-700">
              Tài khoản liên kết Google
            </span>
          )}
        </div>
        <div className="text-xs text-rose-700/80 leading-relaxed">
          {hasGoogleLinked
            ? 'Tài khoản Google không bắt buộc nhập mật khẩu — bạn có thể để trống ô mật khẩu và nhấn "Xóa tài khoản" để xác nhận xóa vĩnh viễn.'
            : 'Nhập mật khẩu hiện tại (tùy chọn nếu tài khoản chỉ đăng nhập bằng Google) để xác nhận xóa tài khoản vĩnh viễn.'}
        </div>
      </div>
      <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-3">
        <input
          type="password"
          value={deletePassword}
          onChange={(e) => setDeletePassword(e.target.value)}
          placeholder={
            hasGoogleLinked
              ? 'Không bắt buộc với tài khoản Google (để trống nếu chưa đặt mật khẩu)'
              : 'Mật khẩu xác nhận (để trống nếu chỉ dùng Google)'
          }
          className="flex-1 h-10 px-3 rounded-lg border border-rose-200 bg-white text-sm outline-none focus:border-rose-500"
        />
        <button
          type="button"
          disabled={deletingAccount}
          onClick={() => void handleDeleteAccount()}
          className="px-4 h-10 rounded-xl bg-rose-600 hover:bg-rose-700 disabled:opacity-60 text-white text-xs font-bold transition-colors flex items-center justify-center gap-1.5"
        >
          <span className="material-symbols-outlined text-[18px]">delete_forever</span>
          <span>{deletingAccount ? 'Đang xóa...' : 'Xóa tài khoản'}</span>
        </button>
      </div>
    </div>
  );
};
