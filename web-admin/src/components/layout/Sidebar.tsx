import React from 'react';
import { canAccessAdminTab, type AdminTabKey } from '../../utils/rbac';
import { formatRoleLabelVi } from '../../utils/cbt';
import { CloseIcon, CompassLogoIcon } from '../common/BrandIcons';

interface SidebarProps {
  currentTab: string;
  onSelectTab: (tab: string) => void;
  userRole?: string;
  isOpen?: boolean;
  onClose?: () => void;
}

interface NavItem {
  tab: AdminTabKey;
  icon: string;
  label: string;
}

interface NavSection {
  title: string;
  items: NavItem[];
}

const NAV_SECTIONS: NavSection[] = [
  {
    title: 'Tổng quan',
    items: [
      { tab: 'dashboard', icon: 'dashboard', label: 'Dashboard' }
    ]
  },
  {
    title: 'Đề thi V-SAT 2026',
    items: [
      { tab: 'exams', icon: 'menu_book', label: 'Danh sách đề thi' },
      { tab: 'create-exam', icon: 'add_circle', label: 'Tạo đề thi mới' },
      { tab: 'blueprints', icon: 'grid_view', label: 'Ma trận đề thi' },
      { tab: 'schedules', icon: 'pending_actions', label: 'Ca thi & Lịch thi' },
      { tab: 'sessions', icon: 'monitoring', label: 'Giám sát & Bảng điểm' }
    ]
  },
  {
    title: 'Ngân hàng câu hỏi',
    items: [
      { tab: 'question-bank', icon: 'database', label: 'Ngân hàng câu hỏi' },
      { tab: 'review-queue', icon: 'rate_review', label: 'Duyệt câu hỏi' },
      { tab: 'import-questions', icon: 'cloud_upload', label: 'Import Excel / Word' }
    ]
  },
  {
    title: 'Thương mại & Gói ôn thi',
    items: [
      { tab: 'packages', icon: 'workspace_premium', label: 'Gói ôn thi' },
      { tab: 'transactions', icon: 'payments', label: 'Đơn hàng & Đối soát' }
    ]
  },
  {
    title: 'Quản trị hệ thống',
    items: [
      { tab: 'users', icon: 'manage_accounts', label: 'Quản lý người dùng' },
      { tab: 'tickets', icon: 'support_agent', label: 'Báo lỗi (Ticket)' },
      { tab: 'audit-logs', icon: 'policy', label: 'Nhật ký kiểm toán' },
      { tab: 'settings', icon: 'settings', label: 'Cấu hình & Quy chuẩn' }
    ]
  }
];

export const Sidebar: React.FC<SidebarProps> = ({
  currentTab,
  onSelectTab,
  userRole,
  isOpen = false,
  onClose
}) => {
  const visibleSections = NAV_SECTIONS
    .map((section) => ({
      ...section,
      items: section.items.filter((item) => canAccessAdminTab(userRole, item.tab))
    }))
    .filter((section) => section.items.length > 0);

  const handleClickTab = (tab: string) => {
    onSelectTab(tab);
    onClose?.();
  };

  return (
    <>
      {/* Mobile / Tablet Drawer Backdrop */}
      {isOpen && (
        <div
          className="fixed inset-0 bg-black/50 z-40 lg:hidden"
          onClick={onClose}
          aria-hidden="true"
        />
      )}

      <aside
        className={`fixed left-0 top-0 h-full w-[260px] bg-surface-container-lowest z-50 flex flex-col justify-between border-r border-outline-variant/30 select-none transition-transform duration-200 ease-out ${
          isOpen ? 'translate-x-0 shadow-2xl' : '-translate-x-full'
        } lg:translate-x-0 lg:shadow-none`}
      >
        <div className="flex flex-col flex-1 min-h-0">
          {/* Brand header */}
          <div className="h-16 px-space-lg flex items-center justify-between gap-2 border-b border-outline-variant/20 flex-shrink-0">
            <div className="flex items-center gap-space-md min-w-0">
              <div className="w-9 h-9 rounded-xl bg-primary flex items-center justify-center text-on-primary shadow-sm flex-shrink-0">
                <CompassLogoIcon className="w-5 h-5" />
              </div>
              <div className="flex flex-col min-w-0">
                <span className="font-headline-sm text-[15px] font-bold text-primary tracking-tight leading-snug truncate">
                  V-SAT COMPASS
                </span>
                <span className="font-label-sm text-[10px] text-on-surface-variant font-medium tracking-normal truncate">
                  Hệ thống Quản trị Học thuật
                </span>
              </div>
            </div>

            {onClose && (
              <button
                type="button"
                onClick={onClose}
                className="lg:hidden p-1.5 rounded-lg text-outline hover:bg-surface-container hover:text-on-surface flex-shrink-0"
                aria-label="Đóng thanh điều hướng"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            )}
          </div>

          {/* Role-filtered Navigation Sections */}
          <div className="flex-1 overflow-y-auto px-space-md py-space-md space-y-space-md">
            {visibleSections.map((section) => (
              <div key={section.title} className="space-y-space-xs">
                <div className="px-space-sm font-label-sm text-[10px] uppercase text-outline font-bold tracking-wider">
                  {section.title}
                </div>
                <nav className="space-y-0.5">
                  {section.items.map((item) => {
                    const isActive = currentTab === item.tab;
                    return (
                      <button
                        key={item.tab}
                        type="button"
                        onClick={() => handleClickTab(item.tab)}
                        className={`w-full flex items-center gap-space-md px-space-sm py-2 rounded-lg font-label-md transition-colors text-left ${
                          isActive
                            ? 'bg-primary-container text-on-primary font-medium shadow-sm'
                            : 'text-on-surface-variant hover:bg-surface-container-high hover:text-on-surface'
                        }`}
                      >
                        <span className="material-symbols-outlined text-[18px]">{item.icon}</span>
                        <span className="truncate">{item.label}</span>
                      </button>
                    );
                  })}
                </nav>
              </div>
            ))}
          </div>
        </div>

        {/* Role Footer */}
        <div className="p-space-md border-t border-outline-variant/30 bg-surface-container-low/50">
          <div className="bg-surface-container-lowest p-space-sm rounded-lg border border-outline-variant/40 space-y-1">
            <div className="flex items-center justify-between gap-2">
              <span className="font-label-sm text-[10px] text-on-surface-variant font-bold uppercase tracking-wider">
                Vai trò
              </span>
              <span className="font-label-sm text-[10px] px-2 py-0.5 rounded bg-primary-fixed text-on-primary-fixed font-bold leading-none">
                {formatRoleLabelVi(userRole || 'CONTENT_ADMIN')}
              </span>
            </div>
            <div className="flex items-center gap-1.5 pt-0.5 text-outline text-[11px] font-body-sm">
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-600 flex-shrink-0" />
              <span className="truncate font-mono text-[10px]">Hệ thống Khảo thí V-SAT</span>
            </div>
          </div>
        </div>
      </aside>
    </>
  );
};
