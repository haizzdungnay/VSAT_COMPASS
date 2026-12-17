import React, { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { confirmPasswordReset, requestPasswordReset } from '../../services/api';
import { validatePasswordStrength } from '../../utils/cbt';
import {
  AlertCircleIcon,
  CheckCircleIcon,
  LockResetIcon,
  LoginIcon,
  SendIcon,
  SpinnerIcon
} from '../../components/common/BrandIcons';

export const ForgotPasswordPage: React.FC = () => {
  const [searchParams] = useSearchParams();
  const initialToken = searchParams.get('token') || '';

  const [step, setStep] = useState<1 | 2 | 3>(initialToken ? 2 : 1);
  const [email, setEmail] = useState('');
  const [token, setToken] = useState(initialToken);
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [infoMsg, setInfoMsg] = useState('');

  const handleRequestReset = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    setInfoMsg('');
    if (!email.trim()) {
      setErrorMsg('Vui lòng nhập email đã đăng ký.');
      return;
    }
    setLoading(true);
    try {
      const msg = await requestPasswordReset(email);
      setInfoMsg(msg);
      setStep(2);
    } catch (err: unknown) {
      setErrorMsg(err instanceof Error ? err.message : 'Không thể gửi yêu cầu khôi phục mật khẩu.');
    } finally {
      setLoading(false);
    }
  };

  const handleConfirmReset = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    if (!token.trim()) {
      setErrorMsg('Vui lòng nhập mã/token đặt lại mật khẩu nhận được từ email.');
      return;
    }
    const pwdErr = validatePasswordStrength(newPassword);
    if (pwdErr) {
      setErrorMsg(pwdErr);
      return;
    }
    if (newPassword !== confirmPassword) {
      setErrorMsg('Mật khẩu xác nhận không khớp.');
      return;
    }

    setLoading(true);
    try {
      const msg = await confirmPasswordReset({ token, newPassword });
      setInfoMsg(msg);
      setStep(3);
    } catch (err: unknown) {
      setErrorMsg(err instanceof Error ? err.message : 'Đặt lại mật khẩu thất bại.');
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
            <LockResetIcon className="w-6 h-6" />
          </Link>
          <h1 className="text-2xl font-black text-on-surface tracking-tight">
            {step === 1
              ? 'Quên mật khẩu'
              : step === 2
              ? 'Đặt lại mật khẩu mới'
              : 'Khôi phục thành công'}
          </h1>
          <p className="text-xs text-on-surface-variant">
            {step === 1
              ? 'Nhập địa chỉ email tài khoản để nhận mã xác nhận đặt lại mật khẩu'
              : step === 2
              ? 'Nhập mã xác nhận từ email và thiết lập mật khẩu mới cho tài khoản'
              : 'Mật khẩu tài khoản của bạn đã được cập nhật thành công'}
          </p>
        </div>

        {errorMsg && (
          <div role="alert" className="p-3.5 rounded-xl bg-error/10 border border-error/30 text-error text-xs font-semibold flex items-start gap-2">
            <AlertCircleIcon className="w-4 h-4 shrink-0 mt-0.5" />
            <span>{errorMsg}</span>
          </div>
        )}

        {infoMsg && step !== 3 && (
          <div className="p-3.5 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-medium flex items-start gap-2">
            <CheckCircleIcon className="w-4 h-4 shrink-0 mt-0.5 text-emerald-600" />
            <span>{infoMsg}</span>
          </div>
        )}

        {step === 1 && (
          <form onSubmit={handleRequestReset} noValidate className="space-y-4">
            <div className="space-y-1.5">
              <label className="text-xs font-bold text-on-surface">Email tài khoản</label>
              <input
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="name@domain.com"
                required
                className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none"
              />
            </div>

            <button
              type="submit"
              disabled={loading}
              className="w-full py-2.5 rounded-xl bg-primary text-on-primary font-bold text-sm shadow-md hover:bg-primary/90 transition-all flex items-center justify-center gap-2 disabled:opacity-50"
            >
              {loading ? (
                <SpinnerIcon className="w-4 h-4 animate-spin" />
              ) : (
                <SendIcon className="w-4 h-4" />
              )}
              <span>{loading ? 'Đang gửi...' : 'Gửi yêu cầu đặt lại mật khẩu'}</span>
            </button>

            <button
              type="button"
              onClick={() => setStep(2)}
              className="w-full py-2 text-xs font-semibold text-primary hover:underline"
            >
              Đã có mã token? Nhập mã ngay
            </button>
          </form>
        )}

        {step === 2 && (
          <form onSubmit={handleConfirmReset} noValidate className="space-y-4">
            <div className="space-y-1.5">
              <label className="text-xs font-bold text-on-surface">Mã đặt lại mật khẩu (Token)</label>
              <input
                type="text"
                value={token}
                onChange={(e) => setToken(e.target.value)}
                placeholder="Dán mã token từ email..."
                required
                className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface font-mono text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none"
              />
            </div>

            <div className="space-y-1.5">
              <label className="text-xs font-bold text-on-surface">Mật khẩu mới</label>
              <input
                type="password"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                placeholder="Tối thiểu 8 ký tự, gồm chữ và số"
                autoComplete="new-password"
                required
                className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none"
              />
            </div>

            <div className="space-y-1.5">
              <label className="text-xs font-bold text-on-surface">Xác nhận mật khẩu mới</label>
              <input
                type="password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Nhập lại mật khẩu mới"
                autoComplete="new-password"
                required
                className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none"
              />
            </div>

            <button
              type="submit"
              disabled={loading}
              className="w-full py-2.5 rounded-xl bg-primary text-on-primary font-bold text-sm shadow-md hover:bg-primary/90 transition-all flex items-center justify-center gap-2 disabled:opacity-50"
            >
              {loading ? (
                <SpinnerIcon className="w-4 h-4 animate-spin" />
              ) : (
                <CheckCircleIcon className="w-4 h-4" />
              )}
              <span>{loading ? 'Đang cập nhật...' : 'Xác nhận đặt lại mật khẩu'}</span>
            </button>

            <button
              type="button"
              onClick={() => {
                setStep(1);
                setErrorMsg('');
              }}
              className="w-full py-1.5 text-xs font-semibold text-outline hover:text-primary"
            >
              ← Quay lại gửi lại email
            </button>
          </form>
        )}

        {step === 3 && (
          <div className="text-center space-y-4 py-2">
            <div className="w-14 h-14 rounded-full bg-emerald-100 text-emerald-600 flex items-center justify-center mx-auto">
              <CheckCircleIcon className="w-7 h-7" />
            </div>
            <p className="text-sm font-medium text-emerald-800">{infoMsg}</p>
            <Link
              to="/login"
              className="inline-flex items-center justify-center gap-2 w-full py-2.5 rounded-xl bg-primary text-on-primary font-bold text-sm hover:bg-primary/90"
            >
              <LoginIcon className="w-4 h-4" />
              <span>Đăng nhập với mật khẩu mới</span>
            </Link>
          </div>
        )}

        <div className="pt-3 border-t border-outline-variant/20 text-center text-xs text-on-surface-variant">
          <Link to="/login" className="font-bold text-primary hover:underline">
            ← Quay về trang Đăng nhập
          </Link>
        </div>
      </div>
    </div>
  );
};
