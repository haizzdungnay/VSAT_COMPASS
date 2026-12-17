import React from 'react';
import type { UserRole, UserSummaryItem } from '../../services/api';
import { formatRoleLabelVi } from '../../utils/cbt';
import { ModalShell } from '../../components/common/ModalShell';

const ASSIGNABLE_ROLES: UserRole[] = ['STUDENT', 'COLLABORATOR', 'CONTENT_ADMIN', 'SUPER_ADMIN'];

function getRoleDescription(role: UserRole): string {
  switch (role) {
    case 'SUPER_ADMIN':
      return 'Toàn quyền hệ thống';
    case 'CONTENT_ADMIN':
      return 'Biên soạn & duyệt đề';
    case 'COLLABORATOR':
      return 'Đóng góp câu hỏi';
    case 'STUDENT':
    default:
      return 'Luyện tập & thi thử';
  }
}

export interface UserRoleModalProps {
  user: UserSummaryItem | null;
  selectedRole: UserRole;
  isSaving: boolean;
  onSelectRole: (role: UserRole) => void;
  onClose: () => void;
  onSave: () => void;
}

export const UserRoleModal: React.FC<UserRoleModalProps> = ({
  user,
  selectedRole,
  isSaving,
  onSelectRole,
  onClose,
  onSave
}) => {
  if (!user) {
    return null;
  }

  const header = (
    <div className="p-5 border-b border-outline-variant/30">
      <h3 id="user-role-modal-title" className="font-headline-sm text-on-surface">
        Cập nhật vai trò người dùng
      </h3>
      <p className="text-body-sm text-outline mt-1">
        Người dùng: <span className="font-semibold text-on-surface">{user.full_name}</span> (ID: #
        {user.id})
      </p>
    </div>
  );

  const footer = (
    <div className="p-4 bg-surface-container-low/50 border-t border-outline-variant/30 flex justify-end gap-2">
      <button
        type="button"
        onClick={onClose}
        disabled={isSaving}
        className="px-4 py-2 rounded-lg border border-outline-variant/60 bg-surface font-label-md text-on-surface hover:bg-surface-container transition-colors disabled:opacity-50"
      >
        Hủy bỏ
      </button>
      <button
        type="button"
        onClick={onSave}
        disabled={isSaving}
        className="px-4 py-2 rounded-lg bg-primary text-on-primary font-label-md hover:bg-primary-container transition-colors disabled:opacity-50"
      >
        {isSaving ? 'Đang lưu...' : 'Xác nhận cập nhật'}
      </button>
    </div>
  );

  return (
    <ModalShell
      isOpen
      onClose={onClose}
      disableClose={isSaving}
      maxWidthClass="max-w-md"
      backdropClassName="bg-black/40"
      panelClassName="rounded-xl shadow-xl animate-in fade-in zoom-in-95 duration-150"
      ariaLabelledBy="user-role-modal-title"
      header={header}
      footer={footer}
    >
      <div className="p-5 space-y-4">
        <div>
          <label className="block text-[11px] font-bold text-outline uppercase tracking-wider mb-2">
            Chọn vai trò mới
          </label>
          <div className="space-y-2">
            {ASSIGNABLE_ROLES.map((r) => (
              <label
                key={r}
                className={`flex items-center justify-between p-3 rounded-lg border cursor-pointer transition-colors ${
                  selectedRole === r
                    ? 'border-primary bg-primary/5 text-primary font-semibold'
                    : 'border-outline-variant/40 hover:bg-surface-container-low text-on-surface'
                }`}
              >
                <div className="flex items-center gap-2">
                  <input
                    type="radio"
                    name="roleSelection"
                    value={r}
                    checked={selectedRole === r}
                    onChange={() => onSelectRole(r)}
                    className="text-primary focus:ring-primary"
                  />
                  <span>{formatRoleLabelVi(r)}</span>
                </div>
                <span className="text-[11px] text-outline">{getRoleDescription(r)}</span>
              </label>
            ))}
          </div>
        </div>

        <div className="p-3 rounded-lg bg-amber-50 border border-amber-200 text-amber-900 text-[12px]">
          <span className="font-bold">Lưu ý:</span> Không thể hạ quyền tài khoản nếu đây là tài
          khoản Quản trị cấp cao duy nhất còn lại trên hệ thống.
        </div>
      </div>
    </ModalShell>
  );
};
