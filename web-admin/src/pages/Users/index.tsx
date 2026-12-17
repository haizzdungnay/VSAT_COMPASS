import React, { useState } from 'react';
import type { UserPageResult, UserRole, UserSummaryItem } from '../../services/api';
import { fetchUsers, lockUser, unlockUser, updateUserRole } from '../../services/api';
import { formatRoleLabelVi } from '../../utils/cbt';
import { getErrorMessage } from '../../utils/formatters';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { useFeedback } from '../../components/common/useFeedback';
import { UsersFilterBar } from './UsersFilterBar';
import { UsersTable } from './UsersTable';
import { UserRoleModal } from './UserRoleModal';

const EMPTY_USERS_PAGE: UserPageResult = {
  content: [],
  totalElements: 0,
  totalPages: 1,
  page: 0,
  size: 20
};

export const UsersPage: React.FC = () => {
  const { toast, confirm } = useFeedback();
  const [roleFilter, setRoleFilter] = useState<string>('ALL');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [keyword, setKeyword] = useState<string>('');
  const [appliedKeyword, setAppliedKeyword] = useState<string>('');
  const [page, setPage] = useState<number>(0);
  const [actionLoadingId, setActionLoadingId] = useState<number | null>(null);

  const [actionError, setActionError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const [editingUser, setEditingUser] = useState<UserSummaryItem | null>(null);
  const [selectedNewRole, setSelectedNewRole] = useState<UserRole>('STUDENT');

  const {
    data: userPage,
    loading,
    error: fetchError,
    reload: loadUsers
  } = useAsyncResource<UserPageResult>(
    () =>
      fetchUsers({
        role: roleFilter,
        status: statusFilter,
        keyword: appliedKeyword.trim() || undefined,
        page,
        size: 20
      }),
    [roleFilter, statusFilter, appliedKeyword, page],
    {
      initialData: EMPTY_USERS_PAGE,
      resetOnError: true,
      fallbackError: 'Không thể tải danh sách người dùng từ máy chủ.'
    }
  );

  const displayedError = actionError || fetchError;

  const handleSearchSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setPage(0);
    setAppliedKeyword(keyword);
  };

  const handleLockToggle = async (user: UserSummaryItem) => {
    const isLocking = user.status !== 'LOCKED';
    const actionLabel = isLocking ? 'khóa' : 'mở khóa';
    const confirmed = await confirm({
      title: isLocking ? 'Khóa tài khoản' : 'Mở khóa tài khoản',
      message: `Bạn có chắc chắn muốn ${actionLabel} tài khoản "${user.full_name}" (${user.email})?`,
      confirmText: isLocking ? 'Khóa tài khoản' : 'Mở khóa',
      danger: isLocking
    });
    if (!confirmed) return;

    setActionLoadingId(user.id);
    setActionError(null);
    setSuccessMessage(null);
    try {
      const res = isLocking ? await lockUser(user.id) : await unlockUser(user.id);
      if (res.ok) {
        const msg = res.message || `Đã ${actionLabel} tài khoản thành công.`;
        setSuccessMessage(msg);
        toast('success', msg);
        await loadUsers();
      } else {
        const msg = res.message || `Không thể ${actionLabel} tài khoản.`;
        setActionError(msg);
        toast('error', msg);
      }
    } catch (err: unknown) {
      const msg = getErrorMessage(err, `Không thể ${actionLabel} tài khoản.`);
      setActionError(msg);
      toast('error', msg);
    } finally {
      setActionLoadingId(null);
    }
  };

  const handleOpenRoleModal = (user: UserSummaryItem) => {
    setEditingUser(user);
    setSelectedNewRole(user.role);
    setActionError(null);
    setSuccessMessage(null);
  };

  const handleSaveRole = async () => {
    if (!editingUser) return;
    if (editingUser.role === selectedNewRole) {
      setEditingUser(null);
      return;
    }

    setActionLoadingId(editingUser.id);
    setActionError(null);
    setSuccessMessage(null);
    try {
      const res = await updateUserRole(editingUser.id, selectedNewRole);
      if (res.ok) {
        setSuccessMessage(
          `Đã cập nhật vai trò của ${editingUser.full_name} thành ${formatRoleLabelVi(selectedNewRole)}.`
        );
        setEditingUser(null);
        await loadUsers();
      } else {
        setActionError(res.message || 'Cập nhật vai trò thất bại.');
      }
    } catch (err: unknown) {
      setActionError(getErrorMessage(err, 'Cập nhật vai trò thất bại.'));
    } finally {
      setActionLoadingId(null);
    }
  };

  return (
    <div className="p-margin space-y-6">
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <h1 className="font-headline-lg text-on-surface">Quản lý người dùng</h1>
          <p className="font-body-md text-outline mt-1">
            Phân quyền tài khoản Quản trị cấp cao, kiểm soát trạng thái đăng nhập và truy cập khảo
            thí.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => {
              setPage(0);
              void loadUsers();
            }}
            disabled={loading}
            className="flex items-center gap-1.5 px-3 py-2 rounded-lg border border-outline-variant/60 bg-surface-container-lowest text-on-surface hover:bg-surface-container font-label-md transition-colors"
          >
            <span className={`material-symbols-outlined text-[18px] ${loading ? 'animate-spin' : ''}`}>
              refresh
            </span>
            <span>Làm mới</span>
          </button>
        </div>
      </div>

      {displayedError && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-300 text-rose-800 flex items-start gap-3">
          <span className="material-symbols-outlined text-[22px] flex-shrink-0 text-rose-600">
            error
          </span>
          <div className="flex-1 text-body-md">
            <span className="font-bold">Lỗi thao tác: </span>
            {displayedError}
          </div>
          {actionError && (
            <button
              type="button"
              onClick={() => setActionError(null)}
              className="text-rose-600 hover:text-rose-800 text-body-sm font-semibold"
            >
              Đóng
            </button>
          )}
        </div>
      )}

      {successMessage && (
        <div className="p-4 rounded-xl bg-emerald-50 border border-emerald-300 text-emerald-800 flex items-start gap-3">
          <span className="material-symbols-outlined text-[22px] flex-shrink-0 text-emerald-600">
            check_circle
          </span>
          <div className="flex-1 text-body-md">
            <span className="font-bold">Thành công: </span>
            {successMessage}
          </div>
          <button
            type="button"
            onClick={() => setSuccessMessage(null)}
            className="text-emerald-600 hover:text-emerald-800 text-body-sm font-semibold"
          >
            Đóng
          </button>
        </div>
      )}

      <UsersFilterBar
        keyword={keyword}
        roleFilter={roleFilter}
        statusFilter={statusFilter}
        onKeywordChange={setKeyword}
        onRoleFilterChange={(value) => {
          setRoleFilter(value);
          setPage(0);
        }}
        onStatusFilterChange={(value) => {
          setStatusFilter(value);
          setPage(0);
        }}
        onSubmit={handleSearchSubmit}
      />

      <UsersTable
        users={userPage.content}
        loading={loading}
        actionLoadingId={actionLoadingId}
        page={page}
        totalPages={Math.max(1, userPage.totalPages || 1)}
        totalElements={userPage.totalElements}
        onPageChange={setPage}
        onOpenRoleModal={handleOpenRoleModal}
        onLockToggle={(user) => void handleLockToggle(user)}
      />

      <UserRoleModal
        user={editingUser}
        selectedRole={selectedNewRole}
        isSaving={Boolean(editingUser && actionLoadingId === editingUser.id)}
        onSelectRole={setSelectedNewRole}
        onClose={() => setEditingUser(null)}
        onSave={() => void handleSaveRole()}
      />
    </div>
  );
};

export default UsersPage;
