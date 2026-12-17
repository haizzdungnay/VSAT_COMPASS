import React from 'react';
import { Link } from 'react-router-dom';

interface VerifyEmailBannerProps {
  onDismiss: () => void;
}

export const VerifyEmailBanner: React.FC<VerifyEmailBannerProps> = ({ onDismiss }) => {
  return (
    <div className="bg-amber-50 border-b border-amber-200 px-3 sm:px-margin py-2">
      <div className="max-w-7xl mx-auto flex flex-wrap items-center justify-between gap-2 text-xs text-amber-900">
        <div className="flex items-center gap-2">
          <span className="material-symbols-outlined text-amber-700 text-[18px]">mail_lock</span>
          <span>
            Email tài khoản chưa được xác thực OTP. Xác thực để bảo mật và khôi phục mật khẩu nhanh
            chóng.
          </span>
        </div>
        <div className="flex items-center gap-2">
          <Link
            to="/student/settings"
            className="px-3 py-1 rounded-lg bg-amber-600 hover:bg-amber-700 text-white font-bold"
          >
            Xác thực ngay
          </Link>
          <button
            type="button"
            onClick={onDismiss}
            className="text-amber-700 hover:text-amber-900 font-semibold"
          >
            Ẩn
          </button>
        </div>
      </div>
    </div>
  );
};
