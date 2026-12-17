import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { registerAccount, type AuthUser } from '../../services/api';
import { validatePasswordStrength } from '../../utils/cbt';
import {
  AlertCircleIcon,
  CompassLogoIcon,
  SpinnerIcon,
  UserPlusIcon
} from '../../components/common/BrandIcons';

interface RegisterPageProps {
  onLoginSuccess: (user: AuthUser) => void;
}

export const RegisterPage: React.FC<RegisterPageProps> = ({ onLoginSuccess }) => {
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [acceptedTerms, setAcceptedTerms] = useState(false);
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');

    if (fullName.trim().length < 2) {
      setErrorMsg('Họ và tên phải có ít nhất 2 ký tự.');
      return;
    }
    if (!email.trim()) {
      setErrorMsg('Vui lòng nhập địa chỉ email.');
      return;
    }
    const pwdErr = validatePasswordStrength(password);
    if (pwdErr) {
      setErrorMsg(pwdErr);
      return;
    }
    if (password !== confirmPassword) {
      setErrorMsg('Mật khẩu xác nhận không khớp.');
      return;
    }
    if (!acceptedTerms) {
      setErrorMsg('Vui lòng đồng ý với Điều khoản sử dụng và Chính sách bảo mật.');
      return;
    }

    setLoading(true);
    try {
      const result = await registerAccount({
        fullName,
        email,
        phone: phone.trim() || undefined,
        password
      });
      if (result.ok && result.user) {
        onLoginSuccess(result.user);
      } else {
        setErrorMsg(result.error || 'Đăng ký thất bại. Vui lòng thử lại.');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-surface-container-low flex items-center justify-center p-4">
      <div className="w-full max-w-md bg-surface border border-outline-variant/30 rounded-2xl shadow-xl p-6 sm:p-8 space-y-5">
        <div className="text-center space-y-1.5">
          <Link
            to="/"
            className="inline-flex items-center justify-center w-12 h-12 rounded-2xl bg-primary/10 text-primary mb-1 hover:bg-primary/15 transition-colors"
            title="Về trang chủ V-SAT Compass"
          >
            <CompassLogoIcon className="w-6 h-6" />
          </Link>
          <h1 className="text-2xl font-black text-on-surface tracking-tight">
            Tạo tài khoản V-SAT Compass
          </h1>
          <p className="text-xs text-on-surface-variant">
            Miễn phí trải nghiệm phòng thi CBT chuẩn V-SAT 2026 và dự đoán điểm chuẩn Đại học
          </p>
        </div>

        {errorMsg && (
          <div role="alert" className="p-3.5 rounded-xl bg-error/10 border border-error/30 text-error text-xs font-semibold flex items-start gap-2">
            <AlertCircleIcon className="w-4 h-4 shrink-0 mt-0.5" />
            <span>{errorMsg}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} noValidate className="space-y-3.5">
          <div className="space-y-1">
            <label className="text-xs font-bold text-on-surface">Họ và tên *</label>
            <input
              type="text"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              placeholder="Nguyễn Minh Khôi"
              autoComplete="name"
              required
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none"
            />
          </div>

          <div className="space-y-1">
            <label className="text-xs font-bold text-on-surface">Email *</label>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="student@example.com"
              autoComplete="email"
              required
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none"
            />
          </div>

          <div className="space-y-1">
            <label className="text-xs font-bold text-on-surface">Số điện thoại (tùy chọn)</label>
            <input
              type="tel"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              placeholder="09xx xxx xxx"
              autoComplete="tel"
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div className="space-y-1">
              <label className="text-xs font-bold text-on-surface">Mật khẩu *</label>
              <input
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Ít nhất 8 ký tự"
                autoComplete="new-password"
                required
                className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none"
              />
            </div>

            <div className="space-y-1">
              <label className="text-xs font-bold text-on-surface">Xác nhận mật khẩu *</label>
              <input
                type="password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Nhập lại mật khẩu"
                autoComplete="new-password"
                required
                className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none"
              />
            </div>
          </div>

          <p className="text-[11px] text-outline">
            Mật khẩu cần tối thiểu 8 ký tự, bao gồm cả chữ cái và chữ số.
          </p>

          <label className="flex items-start gap-2.5 text-xs text-on-surface-variant cursor-pointer pt-1">
            <input
              type="checkbox"
              checked={acceptedTerms}
              onChange={(e) => setAcceptedTerms(e.target.checked)}
              className="mt-0.5 rounded border-outline-variant text-primary focus:ring-primary"
            />
            <span>
              Tôi đồng ý với{' '}
              <Link to="/terms" target="_blank" className="text-primary font-semibold hover:underline">
                Điều khoản sử dụng
              </Link>{' '}
              và{' '}
              <Link to="/privacy" target="_blank" className="text-primary font-semibold hover:underline">
                Chính sách bảo mật dữ liệu
              </Link>
              .
            </span>
          </label>

          <button
            type="submit"
            disabled={loading}
            className="w-full py-2.5 rounded-xl bg-primary text-on-primary font-bold text-sm shadow-md hover:bg-primary/90 transition-all flex items-center justify-center gap-2 disabled:opacity-50"
          >
            {loading ? (
              <SpinnerIcon className="w-4 h-4 animate-spin" />
            ) : (
              <UserPlusIcon className="w-4 h-4" />
            )}
            <span>{loading ? 'Đang tạo tài khoản...' : 'Đăng ký tài khoản'}</span>
          </button>
        </form>

        <div className="pt-3 border-t border-outline-variant/20 text-center text-xs text-on-surface-variant">
          Đã có tài khoản?{' '}
          <Link to="/login" className="font-bold text-primary hover:underline">
            Đăng nhập ngay
          </Link>
        </div>
      </div>
    </div>
  );
};
