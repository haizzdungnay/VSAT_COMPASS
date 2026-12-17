import React from 'react';

const ROLE_OPTIONS: Array<{ value: string; label: string }> = [
  { value: 'ALL', label: 'Tất cả vai trò' },
  { value: 'STUDENT', label: 'Thí sinh' },
  { value: 'COLLABORATOR', label: 'Cộng tác viên' },
  { value: 'CONTENT_ADMIN', label: 'Quản trị học thuật' },
  { value: 'SUPER_ADMIN', label: 'Quản trị cấp cao' }
];

const STATUS_OPTIONS: Array<{ value: string; label: string }> = [
  { value: 'ALL', label: 'Tất cả trạng thái' },
  { value: 'ACTIVE', label: 'Đang hoạt động' },
  { value: 'LOCKED', label: 'Đã khóa' },
  { value: 'SUSPENDED', label: 'Tạm ngưng' },
  { value: 'DEACTIVATED', label: 'Vô hiệu hóa' }
];

export interface UsersFilterBarProps {
  keyword: string;
  roleFilter: string;
  statusFilter: string;
  onKeywordChange: (value: string) => void;
  onRoleFilterChange: (value: string) => void;
  onStatusFilterChange: (value: string) => void;
  onSubmit: (e: React.FormEvent) => void;
}

export const UsersFilterBar: React.FC<UsersFilterBarProps> = ({
  keyword,
  roleFilter,
  statusFilter,
  onKeywordChange,
  onRoleFilterChange,
  onStatusFilterChange,
  onSubmit
}) => {
  return (
    <div className="p-4 rounded-xl bg-surface-container-lowest border border-outline-variant/30 space-y-4">
      <form onSubmit={onSubmit} className="grid grid-cols-1 md:grid-cols-12 gap-3 items-center">
        <div className="md:col-span-5 relative">
          <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-outline text-[18px]">
            search
          </span>
          <input
            type="text"
            value={keyword}
            onChange={(e) => onKeywordChange(e.target.value)}
            placeholder="Tìm theo tên, email, số điện thoại..."
            className="w-full pl-9 pr-3 py-2 rounded-lg border border-outline-variant/60 bg-surface font-body-sm text-on-surface focus:outline-none focus:ring-2 focus:ring-primary/20"
          />
        </div>

        <div className="md:col-span-3">
          <select
            value={roleFilter}
            onChange={(e) => onRoleFilterChange(e.target.value)}
            className="w-full px-3 py-2 rounded-lg border border-outline-variant/60 bg-surface font-body-sm text-on-surface focus:outline-none focus:ring-2 focus:ring-primary/20"
          >
            {ROLE_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>

        <div className="md:col-span-3">
          <select
            value={statusFilter}
            onChange={(e) => onStatusFilterChange(e.target.value)}
            className="w-full px-3 py-2 rounded-lg border border-outline-variant/60 bg-surface font-body-sm text-on-surface focus:outline-none focus:ring-2 focus:ring-primary/20"
          >
            {STATUS_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>

        <div className="md:col-span-1">
          <button
            type="submit"
            className="w-full py-2 bg-primary text-on-primary rounded-lg font-label-md hover:bg-primary-container transition-colors"
          >
            Lọc
          </button>
        </div>
      </form>
    </div>
  );
};
