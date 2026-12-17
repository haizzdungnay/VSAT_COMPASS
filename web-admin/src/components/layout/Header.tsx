import React, { useEffect, useState } from 'react';
import { checkBackendHealth, resolveMediaUrl, type AuthUser, type WebRole } from '../../services/api';
import { formatRoleLabelVi } from '../../utils/cbt';

interface HeaderProps {
  currentTabName: string;
  onSearchChange?: (val: string) => void;
  role?: WebRole;
  currentUser?: AuthUser | null;
  onLogout?: () => void;
  onToggleSidebar?: () => void;
  onHomeClick?: () => void;
  onProfileClick?: () => void;
}

export const Header: React.FC<HeaderProps> = ({
  currentTabName,
  onSearchChange,
  role = 'STUDENT',
  currentUser,
  onLogout,
  onToggleSidebar,
  onHomeClick,
  onProfileClick
}) => {
  const [backendHealthy, setBackendHealthy] = useState<boolean | null>(null);
  const [avatarBrokenUrl, setAvatarBrokenUrl] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    const pollHealth = () => {
      checkBackendHealth()
        .then((healthy) => {
          if (!cancelled) setBackendHealthy(healthy);
        })
        .catch(() => {
          if (!cancelled) setBackendHealthy(false);
        });
    };

    pollHealth();
    const timer = window.setInterval(pollHealth, 60000);
    return () => {
      cancelled = true;
      window.clearInterval(timer);
    };
  }, []);

  const backendRoleLabel = formatRoleLabelVi(currentUser?.role || role);
  const displayName = currentUser?.fullName || (role === 'ADMIN' ? 'Quản trị viên' : 'Thí sinh V-SAT 2026');
  const subtitle = currentUser?.email || (role === 'ADMIN' ? 'Cổng quản trị nội dung' : 'Tài khoản luyện thi');
  const resolvedAvatarUrl = resolveMediaUrl(currentUser?.avatarUrl);
  const avatarUrl = resolvedAvatarUrl && resolvedAvatarUrl !== avatarBrokenUrl ? resolvedAvatarUrl : null;

  const isHealthy = backendHealthy !== false;

  return (
    <header
      className={`fixed top-0 left-0 ${
        role === 'ADMIN' ? 'lg:left-[260px]' : ''
      } right-0 h-16 bg-surface-container-lowest/95 z-40 border-b border-outline-variant/40 flex items-center justify-between gap-2 px-3 sm:px-margin`}
    >
      <div className="flex items-center gap-2 sm:gap-space-lg min-w-0">
        {role === 'ADMIN' && onToggleSidebar && (
          <button
            type="button"
            onClick={onToggleSidebar}
            className="lg:hidden p-2 rounded-lg text-on-surface hover:bg-surface-container flex-shrink-0"
            aria-label="Mở menu điều hướng"
          >
            <span className="material-symbols-outlined text-[22px]">menu</span>
          </button>
        )}

        <div className="flex items-center gap-1 sm:gap-1.5 text-on-surface-variant font-label-md text-body-sm min-w-0">
          <button
            type="button"
            onClick={onHomeClick}
            className="hover:text-primary cursor-pointer transition-colors font-bold flex-shrink-0"
          >
            V-SAT
          </button>
          <span className="material-symbols-outlined text-[14px] text-outline flex-shrink-0">chevron_right</span>
          <span className="text-on-surface font-semibold truncate">{currentTabName}</span>
        </div>

        {role === 'ADMIN' && onSearchChange && (
          <div className="relative hidden xl:block w-72">
            <span className="material-symbols-outlined absolute left-2.5 top-1/2 -translate-y-1/2 text-outline text-[18px]">
              search
            </span>
            <input
              onChange={(e) => onSearchChange(e.target.value)}
              className="w-full h-9 pl-9 pr-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40 text-on-surface placeholder:text-outline focus:outline-none focus:border-primary-container focus:ring-1 focus:ring-primary-container transition-all"
              placeholder="Tìm kiếm mã đề, môn thi..."
              type="text"
            />
          </div>
        )}
      </div>

      <div className="flex items-center gap-2 sm:gap-space-md flex-shrink-0">
        <div
          className={`hidden xl:flex items-center gap-2 px-space-sm py-1 rounded-lg border font-label-sm ${
            isHealthy
              ? 'bg-surface-container border-outline-variant/30 text-on-surface-variant'
              : 'bg-rose-50 border-rose-200 text-rose-700'
          }`}
          title={backendHealthy === null ? 'Đang kiểm tra kết nối API' : isHealthy ? 'Máy chủ API hoạt động bình thường' : 'Không thể kết nối máy chủ API'}
        >
          <span
            className={`w-2 h-2 rounded-full flex-shrink-0 ${
              backendHealthy === null
                ? 'bg-amber-500'
                : isHealthy
                ? 'bg-emerald-600'
                : 'bg-rose-600'
            }`}
          />
          <span className="truncate font-medium">
            {isHealthy ? 'Hệ thống Khảo thí V-SAT 2026' : 'Mất kết nối máy chủ API'}
          </span>
        </div>

        <div className="hidden sm:flex items-center gap-1 bg-secondary-fixed/50 px-2 py-1 rounded-lg">
          <span className="material-symbols-outlined text-on-secondary-fixed-variant text-[16px]">
            {role === 'ADMIN' ? 'admin_panel_settings' : 'school'}
          </span>
          <span className="font-label-sm text-[11px] font-bold text-on-secondary-fixed-variant tracking-tight">
            {backendRoleLabel}
          </span>
        </div>

        {onLogout && (
          <button
            type="button"
            onClick={onLogout}
            className="px-2 sm:px-2.5 py-1.5 rounded-lg font-bold text-rose-600 hover:bg-rose-50 border border-rose-200/60 flex items-center gap-1 transition-all text-xs"
            title="Đăng xuất"
          >
            <span className="material-symbols-outlined text-[15px]">logout</span>
            <span className="hidden md:inline text-[11px]">Đăng xuất</span>
          </button>
        )}

        <div className="hidden sm:block h-6 w-px bg-outline-variant/40 mx-0.5" />

        <button
          type="button"
          onClick={onProfileClick}
          className="flex items-center gap-space-sm pl-1 pr-1.5 py-1 rounded-xl hover:bg-surface-container-low transition-colors group text-left"
          title="Mở cài đặt hồ sơ cá nhân"
        >
          {avatarUrl ? (
            <img
              src={avatarUrl}
              alt={displayName}
              onError={() => setAvatarBrokenUrl(avatarUrl)}
              className="w-8 h-8 rounded-full object-cover border border-outline-variant/40 flex-shrink-0"
            />
          ) : (
            <div className="w-8 h-8 rounded-full bg-primary flex items-center justify-center flex-shrink-0">
              <span className="material-symbols-outlined text-on-primary text-[18px]">
                {role === 'ADMIN' ? 'person' : 'face'}
              </span>
            </div>
          )}
          <div className="hidden md:flex flex-col text-left max-w-[160px]">
            <span className="font-label-md text-on-surface group-hover:text-primary leading-tight truncate text-[13px] transition-colors">
              {displayName}
            </span>
            <span className="font-body-sm text-[11px] text-on-surface-variant leading-tight truncate">
              {subtitle}
            </span>
          </div>
        </button>
      </div>
    </header>
  );
};
