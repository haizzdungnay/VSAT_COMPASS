import React, { useState } from 'react';
import {
  confirmEmailVerificationOtp,
  sendEmailVerificationOtp,
  type AuthUser
} from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';
import { useFeedback } from '../../components/common/useFeedback';

export interface EmailVerificationBannerProps {
  email?: string;
  isEmailVerified: boolean;
  onUserUpdated?: (user: AuthUser) => void;
}

export const EmailVerificationBanner: React.FC<EmailVerificationBannerProps> = ({
  email,
  isEmailVerified,
  onUserUpdated
}) => {
  const { toast } = useFeedback();
  const [sendingOtp, setSendingOtp] = useState<boolean>(false);
  const [confirmingOtp, setConfirmingOtp] = useState<boolean>(false);
  const [otpSent, setOtpSent] = useState<boolean>(false);
  const [otpCode, setOtpCode] = useState<string>('');

  const handleSendVerificationOtp = async () => {
    setSendingOtp(true);
    try {
      const msg = await sendEmailVerificationOtp();
      setOtpSent(true);
      toast('success', msg);
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Không thể gửi mã OTP xác thực.'));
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
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Xác thực OTP thất bại.'));
    } finally {
      setConfirmingOtp(false);
    }
  };

  return (
    <div
      className={`p-5 rounded-2xl border shadow-sm space-y-4 ${
        isEmailVerified ? 'bg-emerald-50/40 border-emerald-200' : 'bg-amber-50/60 border-amber-300'
      }`}
    >
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="flex items-start gap-3">
          <div
            className={`w-10 h-10 rounded-xl flex items-center justify-center flex-shrink-0 ${
              isEmailVerified ? 'bg-emerald-100 text-emerald-700' : 'bg-amber-100 text-amber-800'
            }`}
          >
            <span className="material-symbols-outlined text-[22px]">
              {isEmailVerified ? 'mark_email_read' : 'mail_lock'}
            </span>
          </div>
          <div>
            <div className="flex items-center gap-2 flex-wrap">
              <span className="text-sm font-bold text-on-surface">Xác thực địa chỉ Email</span>
              <span
                className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                  isEmailVerified
                    ? 'bg-emerald-100 text-emerald-800'
                    : 'bg-amber-200 text-amber-900'
                }`}
              >
                {isEmailVerified ? 'Đã xác thực' : 'Chưa xác thực'}
              </span>
            </div>
            <div className="text-xs text-on-surface-variant mt-0.5">
              {isEmailVerified
                ? `Email ${email} đã được xác thực để bảo vệ tài khoản và khôi phục mật khẩu.`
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
            <span>
              {sendingOtp ? 'Đang gửi...' : otpSent ? 'Gửi lại mã OTP' : 'Gửi mã xác thực OTP'}
            </span>
          </button>
        )}
      </div>

      {!isEmailVerified && (
        <form
          onSubmit={(e) => void handleConfirmVerificationOtp(e)}
          className="flex flex-col sm:flex-row items-stretch sm:items-center gap-2.5 pt-1"
        >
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
  );
};
