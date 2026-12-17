import React from 'react';
import type { UserRole, UserStatus, UserSummaryItem } from '../../services/api';
import { resolveMediaUrl } from '../../services/api';
import { formatRoleLabelVi } from '../../utils/cbt';
import { formatDateTime } from '../../utils/formatters';
import { PaginationBar } from '../../components/common/PaginationBar';

function getRoleBadgeClass(role: UserRole): string {
  switch (role) {
    case 'SUPER_ADMIN':
      return 'bg-amber-100 text-amber-900 border-amber-300';
    case 'CONTENT_ADMIN':
      return 'bg-primary-fixed text-on-primary-fixed border-primary/30';
    case 'COLLABORATOR':
      return 'bg-cyan-100 text-cyan-900 border-cyan-300';
    case 'STUDENT':
    default:
      return 'bg-slate-100 text-slate-800 border-slate-300';
  }
}

function getStatusBadge(status: UserStatus): { label: string; className: string; dotClass: string } {
  switch (status) {
    case 'ACTIVE':
      return {
        label: 'Đang hoạt động',
        className: 'bg-emerald-50 text-emerald-700 border-emerald-300',
        dotClass: 'bg-emerald-500'
      };
    case 'LOCKED':
      return {
        label: 'Đã khóa',
        className: 'bg-rose-50 text-rose-700 border-rose-300',
        dotClass: 'bg-rose-500'
      };
    case 'SUSPENDED':
      return {
        label: 'Tạm ngưng',
        className: 'bg-amber-50 text-amber-700 border-amber-300',
        dotClass: 'bg-amber-500'
      };
    case 'DEACTIVATED':
    default:
      return {
        label: 'Vô hiệu hóa',
        className: 'bg-gray-100 text-gray-600 border-gray-300',
        dotClass: 'bg-amber-500'
      };
  }
}

export interface UsersTableProps {
  users: UserSummaryItem[];
  loading: boolean;
  actionLoadingId: number | null;
  page: number;
  totalPages: number;
  totalElements: number;
  onPageChange: (nextPage: number) => void;
  onOpenRoleModal: (user: UserSummaryItem) => void;
  onLockToggle: (user: UserSummaryItem) => void;
}

export const UsersTable: React.FC<UsersTableProps> = ({
  users,
  loading,
  actionLoadingId,
  page,
  totalPages,
  totalElements,
  onPageChange,
  onOpenRoleModal,
  onLockToggle
}) => {
  return (
    <div className="rounded-xl bg-surface-container-lowest border border-outline-variant/30 overflow-hidden shadow-sm">
      <div className="overflow-x-auto">
        <table className="w-full text-left border-collapse">
          <thead>
            <tr className="border-b border-outline-variant/30 bg-surface-container-low/50 text-[11px] font-bold text-outline uppercase tracking-wider">
              <th className="py-3 px-4">Người dùng</th>
              <th className="py-3 px-4">Liên hệ</th>
              <th className="py-3 px-4">Vai trò</th>
              <th className="py-3 px-4">Trạng thái</th>
              <th className="py-3 px-4">Ngày tạo / Đăng nhập cuối</th>
              <th className="py-3 px-4 text-right">Thao tác</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-outline-variant/20 font-body-sm text-on-surface">
            {loading && users.length === 0 ? (
              <tr>
                <td colSpan={6} className="py-12 text-center text-outline">
                  <span className="material-symbols-outlined text-[32px] animate-spin text-primary block mx-auto mb-2">
                    progress_activity
                  </span>
                  Đang tải dữ liệu người dùng...
                </td>
              </tr>
            ) : users.length === 0 ? (
              <tr>
                <td colSpan={6} className="py-12 text-center text-outline">
                  <span className="material-symbols-outlined text-[36px] text-outline/50 block mx-auto mb-2">
                    person_off
                  </span>
                  Không tìm thấy người dùng phù hợp với bộ lọc.
                </td>
              </tr>
            ) : (
              users.map((user) => {
                const statusBadge = getStatusBadge(user.status);
                const isOperating = actionLoadingId === user.id;

                return (
                  <tr key={user.id} className="hover:bg-surface-container-low/40 transition-colors">
                    <td className="py-3 px-4">
                      <div className="flex items-center gap-3">
                        <div className="w-9 h-9 rounded-full bg-primary/10 text-primary flex items-center justify-center font-bold text-sm uppercase flex-shrink-0">
                          {user.avatar_url ? (
                            <img
                              src={resolveMediaUrl(user.avatar_url) || user.avatar_url}
                              alt={user.full_name}
                              className="w-full h-full rounded-full object-cover"
                            />
                          ) : (
                            (user.full_name || 'U').charAt(0)
                          )}
                        </div>
                        <div>
                          <div className="font-semibold text-on-surface">{user.full_name}</div>
                          <div className="text-[11px] text-outline font-mono">ID: #{user.id}</div>
                        </div>
                      </div>
                    </td>

                    <td className="py-3 px-4">
                      <div className="text-on-surface">{user.email}</div>
                      <div className="text-[12px] text-outline">{user.phone || '—'}</div>
                    </td>

                    <td className="py-3 px-4">
                      <span
                        className={`inline-block px-2.5 py-0.5 rounded-full text-[10px] font-bold tracking-wider border ${getRoleBadgeClass(user.role)}`}
                      >
                        {formatRoleLabelVi(user.role)}
                      </span>
                    </td>

                    <td className="py-3 px-4">
                      <span
                        className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-medium border ${statusBadge.className}`}
                      >
                        <span className={`w-1.5 h-1.5 rounded-full ${statusBadge.dotClass}`} />
                        {statusBadge.label}
                      </span>
                    </td>

                    <td className="py-3 px-4 text-[12px]">
                      <div>Tạo: {formatDateTime(user.created_at, { fallback: 'Chưa đăng nhập' })}</div>
                      <div className="text-outline">
                        Đăng nhập:{' '}
                        {formatDateTime(user.last_login_at, { fallback: 'Chưa đăng nhập' })}
                      </div>
                    </td>

                    <td className="py-3 px-4 text-right">
                      <div className="inline-flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => onOpenRoleModal(user)}
                          disabled={isOperating}
                          title="Đổi vai trò"
                          className="px-2.5 py-1 text-[12px] rounded border border-outline-variant/60 bg-surface hover:bg-surface-container font-medium text-on-surface transition-colors"
                        >
                          Đổi vai trò
                        </button>

                        <button
                          type="button"
                          onClick={() => onLockToggle(user)}
                          disabled={isOperating}
                          title={user.status === 'LOCKED' ? 'Mở khóa tài khoản' : 'Khóa tài khoản'}
                          className={`px-2.5 py-1 text-[12px] rounded border font-medium transition-colors ${
                            user.status === 'LOCKED'
                              ? 'border-emerald-300 bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                              : 'border-rose-300 bg-rose-50 text-rose-700 hover:bg-rose-100'
                          }`}
                        >
                          {isOperating
                            ? 'Đang xử lý...'
                            : user.status === 'LOCKED'
                              ? 'Mở khóa'
                              : 'Khóa'}
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>

      <PaginationBar
        page={page}
        totalPages={totalPages}
        totalElements={totalElements}
        itemLabel="người dùng"
        disabled={loading}
        hideWhenSinglePage={false}
        onPageChange={onPageChange}
      />
    </div>
  );
};
