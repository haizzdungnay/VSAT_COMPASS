import React, { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  loginWithCredentials,
  loginWithGoogle,
  type AuthUser
} from '../../services/api';
import {
  AlertCircleIcon,
  CompassLogoIcon,
  LoginIcon,
  SpinnerIcon
} from '../../components/common/BrandIcons';

interface LoginPageProps {
  onLoginSuccess: (user: AuthUser) => void;
}

declare global {
  interface Window {
    google?: {
      accounts?: {
        id?: {
          initialize: (config: {
            client_id: string;
            callback: (response: { credential?: string }) => void;
          }) => void;
          renderButton: (
            parent: HTMLElement,
            options: Record<string, unknown>
          ) => void;
        };
      };
    };
  }
}

const GOOGLE_CLIENT_ID = (import.meta.env.VITE_GOOGLE_CLIENT_ID as string | undefined)?.trim() || '';

export const LoginPage: React.FC<LoginPageProps> = ({ onLoginSuccess }) => {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [googleLoading, setGoogleLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [googleNotice, setGoogleNotice] = useState('');
  const googleBtnRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!GOOGLE_CLIENT_ID || !googleBtnRef.current) return;
    let cancelled = false;

    const initGoogle = () => {
      if (cancelled || !googleBtnRef.current || !window.google?.accounts?.id) return;
      window.google.accounts.id.initialize({
        client_id: GOOGLE_CLIENT_ID,
        callback: async (response) => {
          if (!response.credential) {
            setErrorMsg('Không nhận được mã xác thực từ Google.');
            return;
          }
          setGoogleLoading(true);
          setErrorMsg('');
          try {
            const res = await loginWithGoogle(response.credential);
            if (res.ok && res.user) {
              onLoginSuccess(res.user);
            } else {
              setErrorMsg(res.error || 'Đăng nhập Google thất bại.');
            }
          } finally {
            setGoogleLoading(false);
          }
        }
      });
      googleBtnRef.current.innerHTML = '';
      const measuredWidth =
        googleBtnRef.current.parentElement?.clientWidth ||
        googleBtnRef.current.clientWidth ||
        340;
      const gsiWidth = Math.min(340, Math.max(240, Math.floor(measuredWidth)));
      window.google.accounts.id.renderButton(googleBtnRef.current, {
        theme: 'outline',
        size: 'large',
        width: gsiWidth,
        text: 'signin_with',
        locale: 'vi'
      });
    };

    if (window.google?.accounts?.id) {
      initGoogle();
      return () => {
        cancelled = true;
      };
    }

    const script = document.createElement('script');
    script.src = 'https://accounts.google.com/gsi/client';
    script.async = true;
    script.defer = true;
    script.onload = initGoogle;
    script.onerror = () => {
      if (!cancelled) {
        setGoogleNotice('Không thể tải Google Sign-In vào lúc này. Vui lòng đăng nhập bằng Email.');
      }
    };
    document.head.appendChild(script);

    return () => {
      cancelled = true;
    };
  }, [onLoginSuccess]);

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!email.trim() || !password) {
      setErrorMsg('Vui lòng nhập đầy đủ email và mật khẩu.');
      return;
    }
    setLoading(true);
    setErrorMsg('');
    try {
      const result = await loginWithCredentials(email, password);
      if (result.ok && result.user) {
        onLoginSuccess(result.user);
      } else {
        setErrorMsg(result.error || 'Đăng nhập thất bại. Vui lòng kiểm tra lại thông tin.');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-surface-container-low flex flex-col items-center justify-center p-4">
      <div className="w-full max-w-md bg-surface border border-outline-variant/30 rounded-2xl shadow-xl p-6 sm:p-8 space-y-6">
        <div className="text-center space-y-2">
          <Link
            to="/"
            className="inline-flex items-center justify-center w-14 h-14 rounded-2xl bg-primary/10 text-primary mb-1 shadow-sm hover:bg-primary/15 transition-colors"
            title="Về trang chủ V-SAT Compass"
          >
            <CompassLogoIcon className="w-7 h-7" />
          </Link>
          <h2 className="text-2xl font-black text-on-surface tracking-tight">V-SAT Compass</h2>
          <div className="text-sm text-on-surface-variant font-medium">
            Đăng nhập Hệ thống Khảo thí &amp; Tuyển sinh 2026
          </div>
        </div>

        {errorMsg && (
          <div role="alert" className="p-3.5 rounded-xl bg-error/10 border border-error/30 text-error text-xs font-semibold flex items-start gap-2">
            <AlertCircleIcon className="w-4 h-4 shrink-0 mt-0.5" />
            <span>{errorMsg}</span>
          </div>
        )}

        <form onSubmit={handleLogin} noValidate className="space-y-4">
          <div className="space-y-1.5">
            <label className="text-xs font-bold text-on-surface">Email đăng nhập</label>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="name@domain.com"
              autoComplete="email"
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all"
              required
            />
          </div>

          <div className="space-y-1.5">
            <div className="flex items-center justify-between">
              <label className="text-xs font-bold text-on-surface">Mật khẩu</label>
              <Link
                to="/forgot-password"
                className="text-xs font-semibold text-primary hover:underline"
              >
                Quên mật khẩu?
              </Link>
            </div>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••"
              autoComplete="current-password"
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all"
              required
            />
          </div>

          <button
            type="submit"
            disabled={loading || googleLoading}
            className="w-full py-2.5 rounded-xl bg-primary text-on-primary font-bold text-sm shadow-md hover:bg-primary/90 transition-all flex items-center justify-center gap-2 disabled:opacity-50"
          >
            {loading ? (
              <SpinnerIcon className="w-4 h-4 animate-spin" />
            ) : (
              <LoginIcon className="w-4 h-4" />
            )}
            <span>Đăng nhập</span>
          </button>
        </form>

        {/* Divider */}
        <div className="relative flex items-center py-1">
          <div className="flex-grow border-t border-outline-variant/30" />
          <span className="flex-shrink mx-3 text-[11px] font-semibold text-outline uppercase">
            Hoặc
          </span>
          <div className="flex-grow border-t border-outline-variant/30" />
        </div>

        {/* Google Sign-In Section */}
        <div className="space-y-2">
          {GOOGLE_CLIENT_ID ? (
            <div className="flex flex-col items-center gap-2 w-full max-w-full overflow-hidden">
              <div ref={googleBtnRef} className="w-full max-w-full flex justify-center min-h-[40px] overflow-hidden" />
              {googleLoading && (
                <span className="text-xs text-outline">Đang xác thực với Google...</span>
              )}
            </div>
          ) : (
            <button
              type="button"
              onClick={() =>
                setGoogleNotice(
                  'Đăng nhập bằng Google chưa được kích hoạt trên môi trường local dev (thiếu VITE_GOOGLE_CLIENT_ID). Vui lòng dùng Email & Mật khẩu.'
                )
              }
              className="w-full py-2.5 px-4 rounded-xl border border-outline-variant/50 bg-surface-container-lowest hover:bg-surface-container-low text-on-surface text-xs font-bold flex items-center justify-center gap-2.5 transition-colors"
            >
              <span className="w-4 h-4 rounded-full bg-primary/15 text-primary font-black text-[11px] flex items-center justify-center">
                G
              </span>
              <span>Đăng nhập bằng Google</span>
            </button>
          )}
          {googleNotice && (
            <p className="text-[11px] text-amber-800 bg-amber-50 border border-amber-200 rounded-lg p-2.5 leading-snug">
              {googleNotice}
            </p>
          )}
        </div>

        {/* Footer links */}
        <div className="pt-2 border-t border-outline-variant/20 space-y-3 text-center text-xs">
          <p className="text-on-surface-variant">
            Chưa có tài khoản V-SAT Compass?{' '}
            <Link to="/register" className="font-bold text-primary hover:underline whitespace-nowrap">
              Đăng ký miễn phí
            </Link>
          </p>
          <div className="flex flex-wrap items-center justify-center gap-x-3 gap-y-1 text-[11px] text-outline">
            <Link to="/" className="hover:text-primary">Trang chủ</Link>
            <span>•</span>
            <Link to="/pricing" className="hover:text-primary">Bảng giá</Link>
            <span>•</span>
            <Link to="/privacy" className="hover:text-primary">Bảo mật</Link>
            <span>•</span>
            <Link to="/terms" className="hover:text-primary">Điều khoản</Link>
          </div>
        </div>
      </div>
    </div>
  );
};
