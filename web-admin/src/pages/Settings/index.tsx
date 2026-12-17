import React, { useState } from 'react';
import {
  changeMyPassword,
  confirmEmailVerificationOtp,
  deleteMyAccount,
  getStoredUser,
  resolveMediaUrl,
  sendEmailVerificationOtp,
  updateMyProfile,
  uploadAvatarFile,
  type AuthUser
} from '../../services/api';
import { VSAT_SPEC } from '../../types/exam';
import { validatePasswordStrength } from '../../utils/cbt';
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
  const [emailChangePassword, setEmailChangePassword] = useState<string>('');
  const [savingProfile, setSavingProfile] = useState<boolean>(false);
  const [uploadingAvatar, setUploadingAvatar] = useState<boolean>(false);

  // Email verification OTP state
  const [sendingOtp, setSendingOtp] = useState<boolean>(false);
  const [confirmingOtp, setConfirmingOtp] = useState<boolean>(false);
  const [otpSent, setOtpSent] = useState<boolean>(false);
  const [otpCode, setOtpCode] = useState<string>('');

  const [currentPassword, setCurrentPassword] = useState<string>('');
  const [newPassword, setNewPassword] = useState<string>('');
  const [confirmPassword, setConfirmPassword] = useState<string>('');
  const [changingPassword, setChangingPassword] = useState<boolean>(false);

  const [deletePassword, setDeletePassword] = useState<string>('');
  const [deletingAccount, setDeletingAccount] = useState<boolean>(false);

  const isEmailChanged =
    email.trim().toLowerCase() !== (initialUser?.email || '').trim().toLowerCase() &&
    email.trim().length > 0;
  const isEmailVerified = Boolean(initialUser?.emailVerified);

  const handleAvatarUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadingAvatar(true);
    try {
      const result = await uploadAvatarFile(file);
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
        avatarUrl: avatarUrl.trim() || undefined,
        currentPassword: isEmailChanged && emailChangePassword ? emailChangePassword : undefined
      });
      setEmailChangePassword('');
      onUserUpdated?.(updated);
      toast('success', 'Đã cập nhật hồ sơ cá nhân.');
    } catch (err) {
      toast('error', err instanceof Error ? err.message : 'Cập nhật hồ sơ thất bại.');
    } finally {
      setSavingProfile(false);
    }
  };

  const handleSendVerificationOtp = async () => {
    setSendingOtp(true);
    try {
      const msg = await sendEmailVerificationOtp();
      setOtpSent(true);
      toast('success', msg);
    } catch (err) {
      toast('error', err instanceof Error ? err.message : 'Không thể gửi mã OTP xác thực.');
    } finally {
      setSendingOtp(false);
    }
  };

  const handleConfirmVerificationOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!/^[0-9]{6}$/.test(otpCode.trim())) {
      toast('warning', 'Mã OTP phải gồm đúng 6 chữ số.');
      return;
    }
    setConfirmingOtp(true);
    try {
      const updated = await confirmEmailVerificationOtp(otpCode.trim());
      setOtpCode('');
      setOtpSent(false);
      onUserUpdated?.(updated);
      toast('success', 'Xác thực địa chỉ email thành công!');
    } catch (err) {
      toast('error', err instanceof Error ? err.message : 'Xác thực OTP thất bại.');
    } finally {
      setConfirmingOtp(false);
    }
  };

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
      await deleteMyAccount({ password: deletePassword.trim() || undefined });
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
            Cấu hình &amp; Quy chuẩn
          </h1>
          <div className="text-xs text-on-surface-variant font-medium mt-1">
            Quy chuẩn kỹ thuật khảo thí, barem điểm số và thiết lập tài khoản cá nhân trên V-SAT 2026
          </div>
        </div>
      </div>

      {/* Main Scoring Standards Card - Strict WEB-009 DOM Contract: First h3, First p containing '150 điểm thô' and 'Đúng/Sai' */}
      <div className="p-6 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-4">
        <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-primary/10 text-primary text-[11px] font-bold">
          <span className="material-symbols-outlined text-[16px]">gavel</span>
          <span>QUY CHUẨN ĐIỂM SỐ KHẢO THÍ V-SAT 2026</span>
        </div>

        <h3 className="text-xl font-black text-on-surface tracking-tight">
          Quy chuẩn Điểm số &amp; Chấm thi
        </h3>

        <p className="text-sm text-on-surface-variant leading-relaxed max-w-4xl">
          Mỗi đề thi chuẩn V-SAT gồm đúng 25 câu hỏi (6.0 điểm/câu) với tổng điểm tối đa là 150 điểm thô. Thang điểm được cấu trúc theo 4 phần: Phần I gồm 9 câu Đúng/Sai áp dụng thang điểm lũy tiến 1-2-3-6đ theo số ý đúng (54 điểm thô); Phần II gồm 6 câu trắc nghiệm 4 lựa chọn (36 điểm thô); Phần III gồm 5 câu ghép hợp Cột A–B (30 điểm thô); và Phần IV gồm 5 câu trả lời ngắn điền số/từ khóa (30 điểm thô).
        </p>

        {/* Detailed Structure Table driven by VSAT_SPEC */}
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
              {VSAT_SPEC.parts.map((part) => (
                <tr key={part.type} className="hover:bg-surface-container-low/40">
                  <td className="py-2.5 px-3.5 font-bold text-primary whitespace-nowrap">Phần {part.roman}</td>
                  <td className="py-2.5 px-3.5 font-medium">{part.label}</td>
                  <td className="py-2.5 px-3.5 text-center font-mono font-bold">{part.questionCount}</td>
                  <td className="py-2.5 px-3.5 text-center font-mono">{part.pointsPerQuestion.toFixed(1)} đ</td>
                  <td className="py-2.5 px-3.5 text-center font-mono font-bold text-primary">{part.totalPoints.toFixed(1)} đ</td>
                  <td className="py-2.5 px-3.5 text-on-surface-variant">{part.scoringRule}</td>
                </tr>
              ))}
              <tr className="bg-primary/5 font-bold border-t-2 border-primary/20">
                <td className="py-2.5 px-3.5 text-primary" colSpan={2}>TỔNG TOÀN ĐỀ CHUẨN</td>
                <td className="py-2.5 px-3.5 text-center font-mono text-primary font-black">{VSAT_SPEC.totalQuestions} câu</td>
                <td className="py-2.5 px-3.5 text-center font-mono text-primary">{VSAT_SPEC.pointsPerQuestion.toFixed(1)} đ</td>
                <td className="py-2.5 px-3.5 text-center font-mono text-primary font-black">{VSAT_SPEC.maxRawScore.toFixed(1)} đ</td>
                <td className="py-2.5 px-3.5 text-primary font-medium">Thời gian: 90 phút (Toán học, Ngữ văn) | 60 phút (6 môn còn lại)</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      {/* Email Verification OTP Banner */}
      <div className={`p-5 rounded-2xl border shadow-sm space-y-4 ${
        isEmailVerified
          ? 'bg-emerald-50/40 border-emerald-200'
          : 'bg-amber-50/60 border-amber-300'
      }`}>
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="flex items-start gap-3">
            <div className={`w-10 h-10 rounded-xl flex items-center justify-center flex-shrink-0 ${
              isEmailVerified ? 'bg-emerald-100 text-emerald-700' : 'bg-amber-100 text-amber-800'
            }`}>
              <span className="material-symbols-outlined text-[22px]">
                {isEmailVerified ? 'mark_email_read' : 'mail_lock'}
              </span>
            </div>
            <div>
              <div className="flex items-center gap-2 flex-wrap">
                <span className="text-sm font-bold text-on-surface">Xác thực địa chỉ Email</span>
                <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                  isEmailVerified
                    ? 'bg-emerald-100 text-emerald-800'
                    : 'bg-amber-200 text-amber-900'
                }`}>
                  {isEmailVerified ? 'Đã xác thực' : 'Chưa xác thực'}
                </span>
              </div>
              <div className="text-xs text-on-surface-variant mt-0.5">
                {isEmailVerified
                  ? `Email ${initialUser?.email} đã được xác thực để bảo vệ tài khoản và khôi phục mật khẩu.`
                  : 'Xác thực email bằng mã OTP 6 chữ số để tăng cường bảo mật và nhận thông báo kết quả thi.'}
              </div>
            </div>
          </div>

          {!isEmailVerified && (
            <button
              type="button"
              onClick={() => void handleSendVerificationOtp()}
              disabled={sendingOtp}
              className="px-4 py-2 rounded-xl bg-amber-600 hover:bg-amber-700 text-white text-xs font-bold transition-colors flex items-center gap-1.5 flex-shrink-0 disabled:opacity-50"
            >
              <span className="material-symbols-outlined text-[16px]">send</span>
              <span>{sendingOtp ? 'Đang gửi...' : otpSent ? 'Gửi lại mã OTP' : 'Gửi mã xác thực OTP'}</span>
            </button>
          )}
        </div>

        {!isEmailVerified && (
          <form onSubmit={handleConfirmVerificationOtp} className="flex flex-col sm:flex-row items-stretch sm:items-center gap-2.5 pt-1">
            <input
              type="text"
              inputMode="numeric"
              maxLength={6}
              value={otpCode}
              onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
              placeholder="Nhập mã OTP 6 chữ số từ email..."
              className="flex-1 h-10 px-3.5 rounded-xl border border-amber-300 bg-white font-mono text-sm outline-none focus:border-primary"
            />
            <button
              type="submit"
              disabled={confirmingOtp || otpCode.length !== 6}
              className="px-5 h-10 rounded-xl bg-primary hover:bg-primary/90 text-on-primary text-xs font-bold disabled:opacity-50 transition-colors"
            >
              {confirmingOtp ? 'Đang xác thực...' : 'Xác thực'}
            </button>
          </form>
        )}
      </div>

      {/* Real Profile Settings Form (PUT /auth/me) */}
      <form onSubmit={handleSaveProfile} className="p-6 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-5">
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

        {isEmailChanged && (
          <div className="p-4 rounded-xl bg-amber-50/70 border border-amber-200 space-y-2">
            <div className="text-xs font-bold text-amber-900">
              Bạn đang thay đổi địa chỉ Email đăng nhập
            </div>
            <input
              type="password"
              value={emailChangePassword}
              onChange={(e) => setEmailChangePassword(e.target.value)}
              placeholder="Nhập mật khẩu hiện tại để xác nhận đổi email..."
              className="w-full sm:max-w-md h-10 px-3 rounded-lg border border-amber-300 bg-white text-sm outline-none focus:border-primary"
            />
          </div>
        )}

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
      <form onSubmit={handleChangePassword} className="p-6 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-5">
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
        <div className="space-y-1">
          <div className="flex items-center gap-2 flex-wrap">
            <div className="text-base font-bold text-rose-800">Vùng nguy hiểm — Xóa tài khoản</div>
            {initialUser?.hasGoogleLinked && (
              <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-white border border-rose-200 text-rose-700">
                Tài khoản liên kết Google
              </span>
            )}
          </div>
          <div className="text-xs text-rose-700/80 leading-relaxed">
            {initialUser?.hasGoogleLinked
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
              initialUser?.hasGoogleLinked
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
    </div>
  );
};
