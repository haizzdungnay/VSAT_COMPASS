import React, { useState } from 'react';
import { changeMyPassword } from '../../services/api';
import { validatePasswordStrength } from '../../utils/cbt';
import { getErrorMessage } from '../../utils/formatters';
import { useFeedback } from '../../components/common/useFeedback';

export const ChangePasswordForm: React.FC = () => {
  const { toast } = useFeedback();
  const [currentPassword, setCurrentPassword] = useState<string>('');
  const [newPassword, setNewPassword] = useState<string>('');
  const [confirmPassword, setConfirmPassword] = useState<string>('');
  const [changingPassword, setChangingPassword] = useState<boolean>(false);

  const handleChangePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!currentPassword || !newPassword) {
      toast('warning', 'Vui lòng nhập đầy đủ mật khẩu hiện tại và mật khẩu mới.');
      return;
    }
    const pwdErr = validatePasswordStrength(newPassword);
    if (pwdErr) {
      toast('warning', pwdErr);
      return;
    }
    if (newPassword !== confirmPassword) {
      toast('warning', 'Mật khẩu xác nhận không khớp.');
      return;
    }
    setChangingPassword(true);
    try {
      await changeMyPassword({ oldPassword: currentPassword, newPassword });
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      toast('success', 'Đổi mật khẩu thành công.');
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Đổi mật khẩu thất bại.'));
    } finally {
      setChangingPassword(false);
    }
  };

  return (
    <form
      onSubmit={(e) => void handleChangePassword(e)}
      className="p-6 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-5"
    >
      <div>
        <div className="text-base font-bold text-on-surface">Đổi mật khẩu</div>
        <div className="text-xs text-on-surface-variant">
          Mật khẩu mới yêu cầu tối thiểu 8 ký tự, bao gồm cả chữ và số
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <div className="space-y-1.5">
          <label className="text-xs font-bold text-on-surface">Mật khẩu hiện tại</label>
          <input
            type="password"
            value={currentPassword}
            onChange={(e) => setCurrentPassword(e.target.value)}
            className="w-full h-10 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low text-sm outline-none focus:border-primary"
          />
        </div>
        <div className="space-y-1.5">
          <label className="text-xs font-bold text-on-surface">Mật khẩu mới</label>
          <input
            type="password"
            value={newPassword}
            onChange={(e) => setNewPassword(e.target.value)}
            className="w-full h-10 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low text-sm outline-none focus:border-primary"
          />
        </div>
        <div className="space-y-1.5">
          <label className="text-xs font-bold text-on-surface">Xác nhận mật khẩu mới</label>
          <input
            type="password"
            value={confirmPassword}
            onChange={(e) => setConfirmPassword(e.target.value)}
            className="w-full h-10 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low text-sm outline-none focus:border-primary"
          />
        </div>
      </div>

      <div className="flex justify-end">
        <button
          type="submit"
          disabled={changingPassword}
          className="px-5 py-2.5 rounded-xl bg-secondary text-on-secondary text-xs font-bold hover:opacity-90 disabled:opacity-60 transition-all flex items-center gap-1.5 shadow-sm"
        >
          <span className="material-symbols-outlined text-[18px]">lock_reset</span>
          <span>{changingPassword ? 'Đang cập nhật...' : 'Cập nhật mật khẩu'}</span>
        </button>
      </div>
    </form>
  );
};
