import React, { useState } from 'react';
import {
  changeMyPassword,
  deleteMyAccount,
  getStoredUser,
  resolveMediaUrl,
  updateMyProfile,
  uploadMediaFile,
  type AuthUser
} from '../../services/api';
import { useFeedback } from '../../components/common/useFeedback';

interface SettingsPageProps {
  currentUser?: AuthUser | null;
  onUserUpdated?: (user: AuthUser) => void;
  onAccountDeleted?: () => void;
}

export const SettingsPage: React.FC<SettingsPageProps> = ({
  currentUser,
  onUserUpdated,
  onAccountDeleted
}) => {
  const { toast, confirm } = useFeedback();
  const initialUser = currentUser ?? getStoredUser();

  const [fullName, setFullName] = useState<string>(initialUser?.fullName || '');
  const [email, setEmail] = useState<string>(initialUser?.email || '');
  const [phone, setPhone] = useState<string>(initialUser?.phone || '');
  const [avatarUrl, setAvatarUrl] = useState<string>(initialUser?.avatarUrl || '');
  const [savingProfile, setSavingProfile] = useState<boolean>(false);
  const [uploadingAvatar, setUploadingAvatar] = useState<boolean>(false);

  const [currentPassword, setCurrentPassword] = useState<string>('');
  const [newPassword, setNewPassword] = useState<string>('');
  const [confirmPassword, setConfirmPassword] = useState<string>('');
  const [changingPassword, setChangingPassword] = useState<boolean>(false);

  const [deletePassword, setDeletePassword] = useState<string>('');
  const [deletingAccount, setDeletingAccount] = useState<boolean>(false);

  const handleAvatarUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadingAvatar(true);
    try {
      const result = await uploadMediaFile(file, 'AVATAR');
      const nextUrl = result.previewUrl || result.url || '';
      if (!nextUrl) {
        throw new Error('Máy chủ không trả về đường dẫn ảnh.');
      }
      setAvatarUrl(nextUrl);
      toast('success', 'Đã tải ảnh đại diện lên thành công. Nhấn "Lưu hồ sơ" để cập nhật.');
    } catch (err) {
      toast('error', err instanceof Error ? err.message : 'Tải ảnh đại diện thất bại.');
    } finally {
      setUploadingAvatar(false);
      e.target.value = '';
    }
  };

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!fullName.trim()) {
      toast('warning', 'Họ tên không được để trống.');
      return;
    }
    setSavingProfile(true);
    try {
      const updated = await updateMyProfile({
        fullName: fullName.trim(),
        email: email.trim() || undefined,
        phone: phone.trim() || undefined,
        avatarUrl: avatarUrl.trim() || undefined
      });
      onUserUpdated?.(updated);
      toast('success', 'Đã cập nhật hồ sơ cá nhân.');
    } catch (err) {
      toast('error', err instanceof Error ? err.message : 'Cập nhật hồ sơ thất bại.');
    } finally {
      setSavingProfile(false);
    }
  };

  const handleChangePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!currentPassword || !newPassword) {
      toast('warning', 'Vui lòng nhập đầy đủ mật khẩu hiện tại và mật khẩu mới.');
      return;
    }
    if (newPassword.length < 8 || !/^(?=.*[a-zA-Z])(?=.*[0-9]).+$/.test(newPassword)) {
      toast('warning', 'Mật khẩu mới phải có ít nhất 8 ký tự, gồm cả chữ và số.');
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
    } catch (err) {
      toast('error', err instanceof Error ? err.message : 'Đổi mật khẩu thất bại.');
    } finally {
      setChangingPassword(false);
    }
  };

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
      await deleteMyAccount({ password: deletePassword || undefined });
      toast('info', 'Tài khoản đã được xóa. Đang đăng xuất...');
      onAccountDeleted?.();
    } catch (err) {
      toast('error', err instanceof Error ? err.message : 'Không thể xóa tài khoản.');
    } finally {
      setDeletingAccount(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Header Banner - Strict WEB-009 DOM Contract: First h1 */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl md:text-3xl font-black text-on-surface tracking-tight">
            Cấu hình & Quy chuẩn
          </h1>
          <div className="text-xs text-on-surface-variant font-medium mt-1">
            Quy chuẩn kỹ thuật khảo thí, barem điểm số và thiết lập tài khoản cá nhân trên V-SAT 2026
          </div>
        </div>
      </div>

      {/* Main Scoring Standards Card - Strict WEB-009 DOM Contract: First h3, First p containing '150 điểm thô' and 'Đúng/Sai' */}
      <div className="p-6 rounded-2xl bg-surface border border-outline-variant/30 shadow-xs space-y-4">
        <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-primary/10 text-primary text-[11px] font-bold">
          <span className="material-symbols-outlined text-[16px]">gavel</span>
          <span>QUY CHUẨN ĐIỂM SỐ KHẢO THÍ V-SAT 2026</span>
        </div>

        <h3 className="text-xl font-black text-on-surface tracking-tight">
          Quy chuẩn Điểm số & Chấm thi
        </h3>

        <p className="text-sm text-on-surface-variant leading-relaxed max-w-4xl">
          Mỗi đề thi chuẩn V-SAT gồm đúng 25 câu hỏi với tổng điểm tối đa là 150 điểm thô. Thang điểm được cấu trúc theo 4 phần: Phần I gồm 10 câu trắc nghiệm nhiều lựa chọn (40 điểm thô); Phần II gồm 8 câu Đúng/Sai áp dụng thang điểm lũy tiến 1-2-3-6đ theo số ý đúng (48 điểm thô); Phần III gồm 3 câu ghép đôi (27 điểm thô); và Phần IV gồm 4 câu trả lời ngắn điền số/từ khóa (35 điểm thô).
        </p>

        {/* Detailed Structure Table */}
        <div className="overflow-x-auto rounded-xl border border-outline-variant/20">
          <table className="w-full text-left text-xs">
            <thead className="bg-surface-container-high/60 text-on-surface-variant font-bold border-b border-outline-variant/20">
              <tr>
                <th className="py-2.5 px-3.5">Phần thi</th>
                <th className="py-2.5 px-3.5">Định dạng câu hỏi</th>
                <th className="py-2.5 px-3.5 text-center">Số câu</th>
                <th className="py-2.5 px-3.5 text-center">Điểm mỗi câu</th>
                <th className="py-2.5 px-3.5 text-center">Tổng điểm phần</th>
                <th className="py-2.5 px-3.5">Quy tắc chấm điểm chi tiết</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant/10 text-on-surface">
              <tr className="hover:bg-surface-container-low/40">
                <td className="py-2.5 px-3.5 font-bold text-primary">Phần I</td>
                <td className="py-2.5 px-3.5 font-medium">Trắc nghiệm 4 lựa chọn (SINGLE_CHOICE)</td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold">10</td>
                <td className="py-2.5 px-3.5 text-center font-mono">4.0 đ</td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold text-primary">40.0 đ</td>
                <td className="py-2.5 px-3.5 text-on-surface-variant">Chọn đúng đáp án duy nhất: 4đ; sai hoặc không chọn: 0đ.</td>
              </tr>
              <tr className="hover:bg-surface-container-low/40">
                <td className="py-2.5 px-3.5 font-bold text-primary">Phần II</td>
                <td className="py-2.5 px-3.5 font-medium">Trắc nghiệm Đúng/Sai (TRUE_FALSE)</td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold">8</td>
                <td className="py-2.5 px-3.5 text-center font-mono">6.0 đ</td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold text-primary">48.0 đ</td>
                <td className="py-2.5 px-3.5 text-on-surface-variant">4 ý/câu theo thang lũy tiến: đúng 1 ý: 1đ; đúng 2 ý: 2đ; đúng 3 ý: 3đ; đúng cả 4 ý: 6đ.</td>
              </tr>
              <tr className="hover:bg-surface-container-low/40">
                <td className="py-2.5 px-3.5 font-bold text-primary">Phần III</td>
                <td className="py-2.5 px-3.5 font-medium">Ghép đôi tương ứng (MATCHING)</td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold">3</td>
                <td className="py-2.5 px-3.5 text-center font-mono">9.0 đ</td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold text-primary">27.0 đ</td>
                <td className="py-2.5 px-3.5 text-on-surface-variant">Ghép các cặp mệnh đề tương ứng; tính điểm tỷ lệ theo số cặp ghép chính xác.</td>
              </tr>
              <tr className="hover:bg-surface-container-low/40">
                <td className="py-2.5 px-3.5 font-bold text-primary">Phần IV</td>
                <td className="py-2.5 px-3.5 font-medium">Trả lời ngắn / Điền số (SHORT_ANSWER)</td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold">4</td>
                <td className="py-2.5 px-3.5 text-center font-mono">8.75 đ</td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold text-primary">35.0 đ</td>
                <td className="py-2.5 px-3.5 text-on-surface-variant">Điền kết quả số thập phân hoặc từ khóa chính xác theo barem chấp nhận.</td>
              </tr>
              <tr className="bg-primary/5 font-bold border-t-2 border-primary/20">
                <td className="py-2.5 px-3.5 text-primary" colSpan={2}>TỔNG TOÀN ĐỀ CHUẨN</td>
                <td className="py-2.5 px-3.5 text-center font-mono text-primary font-black">25 câu</td>
                <td className="py-2.5 px-3.5 text-center text-outline">-</td>
                <td className="py-2.5 px-3.5 text-center font-mono text-primary font-black">150.0 đ</td>
                <td className="py-2.5 px-3.5 text-primary font-medium">Thời gian: 90 phút (Toán) | 60 phút (7 môn còn lại)</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      {/* Real Profile Settings Form (PUT /auth/me) */}
      <form onSubmit={handleSaveProfile} className="p-6 rounded-2xl bg-surface border border-outline-variant/30 shadow-xs space-y-5">
        <div className="flex items-center justify-between gap-4 flex-wrap">
          <div>
            <div className="text-base font-bold text-on-surface">Hồ sơ tài khoản</div>
            <div className="text-xs text-on-surface-variant">
              Cập nhật thông tin hiển thị và ảnh đại diện đồng bộ qua API xác thực
            </div>
          </div>
          <div className="flex items-center gap-3">
            {avatarUrl ? (
              <img
                src={resolveMediaUrl(avatarUrl) || avatarUrl}
                alt={fullName || 'Avatar'}
                className="w-11 h-11 rounded-full object-cover border border-outline-variant/40"
              />
            ) : (
              <div className="w-11 h-11 rounded-full bg-primary/10 text-primary flex items-center justify-center">
                <span className="material-symbols-outlined text-[22px]">person</span>
              </div>
            )}
            {initialUser?.role && initialUser.role !== 'STUDENT' && (
              <label className="px-3 py-1.5 rounded-lg bg-surface-container hover:bg-surface-container-high border border-outline-variant/40 text-xs font-bold cursor-pointer transition-colors">
                <span>{uploadingAvatar ? 'Đang tải...' : 'Đổi ảnh đại diện'}</span>
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  onChange={handleAvatarUpload}
                  disabled={uploadingAvatar}
                  className="hidden"
                />
              </label>
            )}
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
          <div className="space-y-1.5">
            <label className="text-xs font-bold text-on-surface">Họ và tên</label>
            <input
              type="text"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              className="w-full h-10 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low text-sm outline-none focus:border-primary"
              placeholder="Nguyễn Văn A"
            />
          </div>
          <div className="space-y-1.5">
            <label className="text-xs font-bold text-on-surface">Email liên hệ</label>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="w-full h-10 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low text-sm outline-none focus:border-primary"
              placeholder="email@example.com"
            />
          </div>
          <div className="space-y-1.5">
            <label className="text-xs font-bold text-on-surface">Số điện thoại</label>
            <input
              type="text"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              className="w-full h-10 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low text-sm outline-none focus:border-primary"
              placeholder="09xx xxx xxx"
            />
          </div>
        </div>

        <div className="flex justify-end">
          <button
            type="submit"
            disabled={savingProfile}
            className="px-5 py-2.5 rounded-xl bg-primary text-on-primary text-xs font-bold hover:bg-primary/90 disabled:opacity-60 transition-all flex items-center gap-1.5 shadow-sm"
          >
            <span className="material-symbols-outlined text-[18px]">save</span>
            <span>{savingProfile ? 'Đang lưu...' : 'Lưu hồ sơ'}</span>
          </button>
        </div>
      </form>

      {/* Change Password Form (PUT /auth/me/password) */}
      <form onSubmit={handleChangePassword} className="p-6 rounded-2xl bg-surface border border-outline-variant/30 shadow-xs space-y-5">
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

      {/* Danger Zone (DELETE /auth/me) */}
      <div className="p-6 rounded-2xl bg-rose-50/40 border border-rose-200/80 space-y-4">
        <div>
          <div className="text-base font-bold text-rose-800">Vùng nguy hiểm — Xóa tài khoản</div>
          <div className="text-xs text-rose-700/80">
            Nhập mật khẩu hiện tại (nếu tài khoản đăng nhập bằng mật khẩu) để xác nhận xóa tài khoản vĩnh viễn.
          </div>
        </div>
        <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-3">
          <input
            type="password"
            value={deletePassword}
            onChange={(e) => setDeletePassword(e.target.value)}
            placeholder="Mật khẩu xác nhận (tùy chọn với tài khoản Google)"
            className="flex-1 h-10 px-3 rounded-lg border border-rose-200 bg-white text-sm outline-none focus:border-rose-500"
          />
          <button
            type="button"
            disabled={deletingAccount}
            onClick={handleDeleteAccount}
            className="px-4 h-10 rounded-xl bg-rose-600 hover:bg-rose-700 disabled:opacity-60 text-white text-xs font-bold transition-colors flex items-center justify-center gap-1.5"
          >
            <span className="material-symbols-outlined text-[18px]">delete_forever</span>
            <span>{deletingAccount ? 'Đang xóa...' : 'Xóa tài khoản'}</span>
          </button>
        </div>
      </div>
    </div>
  );
};
