import type { ApiEnvelope, RawPagePayload } from './types';
import {
  ApiError,
  BASE_URL,
  authenticatedFetch,
  extractApiError,
  extractApiErrorDetails,
  parseJsonSafely,
  unwrapPageResult
} from './client';

export type UserRole = 'STUDENT' | 'COLLABORATOR' | 'CONTENT_ADMIN' | 'SUPER_ADMIN';
export type UserStatus = 'ACTIVE' | 'LOCKED' | 'SUSPENDED' | 'DEACTIVATED';

export interface UserSummaryItem {
  id: number;
  full_name: string;
  email: string;
  phone: string | null;
  role: UserRole;
  status: UserStatus;
  avatar_url: string | null;
  created_at: string;
  last_login_at: string | null;
}

export interface UserPageResult {
  content: UserSummaryItem[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
}

export async function fetchUsers(params?: {
  role?: string;
  status?: string;
  keyword?: string;
  page?: number;
  size?: number;
}): Promise<UserPageResult> {
  const page = params?.page ?? 0;
  const size = params?.size ?? 50;
  const query = new URLSearchParams();
  if (params?.role && params.role !== 'ALL') query.append('role', params.role);
  if (params?.status && params.status !== 'ALL') query.append('status', params.status);
  if (params?.keyword && params.keyword.trim()) query.append('keyword', params.keyword.trim());
  query.append('page', page.toString());
  query.append('size', size.toString());

  const res = await authenticatedFetch(`${BASE_URL}/admin/users?${query.toString()}`);
  if (res.ok) {
    const json = await parseJsonSafely<ApiEnvelope<RawPagePayload<UserSummaryItem>>>(res);
    return unwrapPageResult(json?.data, { page, size, emptyTotalPages: 0 });
  }
  if (res.status === 403) {
    throw new ApiError(
      'Không có quyền truy cập: Tài khoản hiện tại cần quyền Quản trị cấp cao',
      403
    );
  }
  const details = await extractApiErrorDetails(
    res,
    `Lỗi tải danh sách người dùng (${res.status})`
  );
  throw new ApiError(details.message, res.status, details.code);
}

async function patchUserLockState(
  id: number,
  action: 'lock' | 'unlock',
  successDefault: string,
  forbiddenMsg: string,
  failurePrefix: string
): Promise<{ ok: boolean; message?: string }> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/users/${id}/${action}`, {
      method: 'PATCH'
    });
    if (res.ok) {
      const json = await parseJsonSafely<ApiEnvelope<unknown>>(res);
      return { ok: true, message: json?.message || successDefault };
    }
    const fallback = res.status === 403 ? forbiddenMsg : `${failurePrefix} (${res.status})`;
    return { ok: false, message: await extractApiError(res, fallback) };
  } catch (err: unknown) {
    return { ok: false, message: err instanceof Error ? err.message : 'Lỗi kết nối máy chủ' };
  }
}

export async function lockUser(id: number): Promise<{ ok: boolean; message?: string }> {
  return patchUserLockState(
    id,
    'lock',
    'Đã khoá tài khoản',
    'Chỉ Quản trị cấp cao mới có quyền khóa tài khoản',
    'Khóa tài khoản thất bại'
  );
}

export async function unlockUser(id: number): Promise<{ ok: boolean; message?: string }> {
  return patchUserLockState(
    id,
    'unlock',
    'Đã mở khoá tài khoản',
    'Chỉ Quản trị cấp cao mới có quyền mở khóa tài khoản',
    'Mở khóa thất bại'
  );
}

export async function updateUserRole(
  id: number,
  role: UserRole
): Promise<{ ok: boolean; data?: UserSummaryItem; message?: string }> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/users/${id}/role`, {
      method: 'PATCH',
      body: JSON.stringify({ role })
    });
    if (res.ok) {
      const json = await parseJsonSafely<ApiEnvelope<UserSummaryItem>>(res);
      return { ok: true, data: json?.data, message: 'Cập nhật vai trò thành công' };
    }
    const fallback =
      res.status === 403
        ? 'Chỉ Quản trị cấp cao mới có quyền thay đổi vai trò người dùng'
        : res.status === 409
          ? 'Xung đột: Không thể hạ quyền Quản trị cấp cao cuối cùng'
          : `Cập nhật vai trò thất bại (${res.status})`;
    return { ok: false, message: await extractApiError(res, fallback) };
  } catch (err: unknown) {
    return { ok: false, message: err instanceof Error ? err.message : 'Lỗi kết nối máy chủ' };
  }
}
