import React, { useState } from 'react';
import {
  resolveMediaUrl,
  updateMyProfile,
  uploadAvatarFile,
  type AuthUser
} from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';
import { useFeedback } from '../../components/common/useFeedback';

export interface ProfileSettingsFormProps {
  initialUser: AuthUser | null;
  onUserUpdated?: (user: AuthUser) => void;
}

export const ProfileSettingsForm: React.FC<ProfileSettingsFormProps> = ({
  initialUser,
  onUserUpdated
}) => {
  const { toast } = useFeedback();
  const [fullName, setFullName] = useState<string>(initialUser?.fullName || '');
  const [email, setEmail] = useState<string>(initialUser?.email || '');
  const [phone, setPhone] = useState<string>(initialUser?.phone || '');
  const [avatarUrl, setAvatarUrl] = useState<string>(initialUser?.avatarUrl || '');
  const [emailChangePassword, setEmailChangePassword] = useState<string>('');
  const [savingProfile, setSavingProfile] = useState<boolean>(false);
  const [uploadingAvatar, setUploadingAvatar] = useState<boolean>(false);

  const isEmailChanged =
    email.trim().toLowerCase() !== (initialUser?.email || '').trim().toLowerCase() &&
    email.trim().length > 0;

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
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Tải ảnh đại diện thất bại.'));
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
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Cập nhật hồ sơ thất bại.'));
    } finally {
      setSavingProfile(false);
    }
  };

  return (
    <form
      onSubmit={(e) => void handleSaveProfile(e)}
      className="p-6 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-5"
    >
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
              onChange={(e) => void handleAvatarUpload(e)}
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
  );
};
