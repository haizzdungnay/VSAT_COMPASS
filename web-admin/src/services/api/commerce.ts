import type {
  AdminPackagePayload,
  AdminPackageUpdateRequest,
  PackageDetailItem,
  PackageSummaryItem,
  PageResult,
  PaymentOrderItem,
  TransactionItem,
  UserExamAccessItem
} from '../../types/commerce';
import type { RawPagePayload } from './types';
import { BASE_URL, requestJson, requestVoid, unwrapPageResult } from './client';
import {
  mapEntitlement,
  mapPackageDetail,
  mapPackageSummary,
  mapPaymentOrder,
  mapTransaction,
  type RawEntitlementPayload,
  type RawPackageDetailPayload,
  type RawPackageSummaryPayload,
  type RawPaymentOrderPayload,
  type RawTransactionPayload
} from './commerceMappers';

export async function fetchPublicPackages(): Promise<PackageSummaryItem[]> {
  const json = await requestJson<RawPackageSummaryPayload[]>(
    `${BASE_URL}/packages`,
    undefined,
    { auth: false, fallbackError: 'Không thể tải danh sách gói ôn thi' }
  );
  return Array.isArray(json.data) ? json.data.map(mapPackageSummary) : [];
}

export async function fetchPublicPackageDetail(id: number): Promise<PackageDetailItem> {
  const json = await requestJson<RawPackageDetailPayload>(
    `${BASE_URL}/packages/${id}`,
    undefined,
    { auth: false, fallbackError: 'Không thể tải chi tiết gói ôn thi' }
  );
  if (!json.data) {
    throw new Error('Phản hồi chi tiết gói ôn thi không hợp lệ.');
  }
  return mapPackageDetail(json.data);
}

export async function createPaymentOrder(payload: {
  examId?: number;
  packageId?: number;
}): Promise<PaymentOrderItem> {
  const json = await requestJson<RawPaymentOrderPayload>(
    `${BASE_URL}/payments/orders`,
    { method: 'POST', body: JSON.stringify(payload) },
    { fallbackError: 'Không thể tạo đơn thanh toán VietQR' }
  );
  if (!json.data) {
    throw new Error('Phản hồi đơn thanh toán không hợp lệ.');
  }
  return mapPaymentOrder(json.data);
}

export async function fetchPaymentOrder(orderCode: string): Promise<PaymentOrderItem> {
  const json = await requestJson<RawPaymentOrderPayload>(
    `${BASE_URL}/payments/orders/${encodeURIComponent(orderCode)}`,
    undefined,
    { fallbackError: 'Không thể kiểm tra trạng thái đơn hàng' }
  );
  if (!json.data) {
    throw new Error('Phản hồi trạng thái đơn hàng không hợp lệ.');
  }
  return mapPaymentOrder(json.data);
}

export async function cancelPaymentOrder(orderCode: string): Promise<PaymentOrderItem> {
  const json = await requestJson<RawPaymentOrderPayload>(
    `${BASE_URL}/payments/orders/${encodeURIComponent(orderCode)}/cancel`,
    { method: 'POST' },
    { fallbackError: 'Không thể hủy đơn hàng' }
  );
  if (!json.data) {
    throw new Error('Phản hồi hủy đơn hàng không hợp lệ.');
  }
  return mapPaymentOrder(json.data);
}

export async function fetchMyEntitlements(): Promise<UserExamAccessItem[]> {
  const json = await requestJson<RawEntitlementPayload[]>(
    `${BASE_URL}/entitlements/me`,
    undefined,
    { fallbackError: 'Không thể tải danh sách đề đã mở khóa' }
  );
  return Array.isArray(json.data) ? json.data.map(mapEntitlement) : [];
}

export async function fetchMyTransactions(page = 0, size = 20): Promise<PageResult<TransactionItem>> {
  const json = await requestJson<RawPagePayload<RawTransactionPayload>>(
    `${BASE_URL}/entitlements/me/transactions?page=${page}&size=${size}`,
    undefined,
    { fallbackError: 'Không thể tải lịch sử giao dịch' }
  );
  return unwrapPageResult(json.data, { page, size, emptyTotalPages: 1 }, mapTransaction);
}

export async function fetchAdminPackages(page = 0, size = 30): Promise<PageResult<PackageSummaryItem>> {
  const json = await requestJson<RawPagePayload<RawPackageSummaryPayload> | RawPackageSummaryPayload[]>(
    `${BASE_URL}/admin/packages?page=${page}&size=${size}`,
    undefined,
    { fallbackError: 'Không thể tải danh sách gói đề thi' }
  );
  return unwrapPageResult(json.data, { page, size, emptyTotalPages: 1 }, mapPackageSummary);
}

export async function fetchAdminPackageDetail(id: number): Promise<PackageDetailItem> {
  const json = await requestJson<RawPackageDetailPayload>(
    `${BASE_URL}/admin/packages/${id}`,
    undefined,
    { fallbackError: 'Không thể tải chi tiết gói đề thi' }
  );
  if (!json.data) {
    throw new Error('Phản hồi chi tiết gói đề thi không hợp lệ.');
  }
  return mapPackageDetail(json.data);
}

export async function createAdminPackage(payload: AdminPackagePayload): Promise<PackageDetailItem> {
  const json = await requestJson<RawPackageDetailPayload>(
    `${BASE_URL}/admin/packages`,
    { method: 'POST', body: JSON.stringify(payload) },
    { fallbackError: 'Không thể tạo gói đề thi' }
  );
  if (!json.data) {
    throw new Error('Phản hồi tạo gói đề thi không hợp lệ.');
  }
  return mapPackageDetail(json.data);
}

export async function updateAdminPackage(
  id: number,
  payload: AdminPackageUpdateRequest
): Promise<PackageDetailItem> {
  const json = await requestJson<RawPackageDetailPayload>(
    `${BASE_URL}/admin/packages/${id}`,
    { method: 'PUT', body: JSON.stringify(payload) },
    { fallbackError: 'Không thể cập nhật gói đề thi' }
  );
  if (!json.data) {
    throw new Error('Phản hồi cập nhật gói đề thi không hợp lệ.');
  }
  return mapPackageDetail(json.data);
}

export async function setAdminPackageStatus(id: number, active: boolean): Promise<PackageDetailItem> {
  const json = await requestJson<RawPackageDetailPayload>(
    `${BASE_URL}/admin/packages/${id}/status?active=${active}`,
    { method: 'PATCH' },
    { fallbackError: 'Không thể đổi trạng thái gói đề thi' }
  );
  if (!json.data) {
    throw new Error('Phản hồi đổi trạng thái gói đề thi không hợp lệ.');
  }
  return mapPackageDetail(json.data);
}

export async function fetchAdminTransactions(params?: {
  status?: string;
  page?: number;
  size?: number;
}): Promise<PageResult<TransactionItem>> {
  const page = params?.page ?? 0;
  const size = params?.size ?? 20;
  const qs = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') qs.set('status', params.status);
  qs.set('page', String(page));
  qs.set('size', String(size));

  const json = await requestJson<RawPagePayload<RawTransactionPayload>>(
    `${BASE_URL}/admin/transactions?${qs.toString()}`,
    undefined,
    { fallbackError: 'Không thể tải danh sách giao dịch' }
  );
  return unwrapPageResult(json.data, { page, size, emptyTotalPages: 1 }, mapTransaction);
}

export async function approveAdminTransaction(id: number, note?: string): Promise<TransactionItem> {
  const json = await requestJson<RawTransactionPayload>(
    `${BASE_URL}/admin/transactions/${id}/approve`,
    { method: 'POST', body: JSON.stringify({ note: note?.trim() || undefined }) },
    { fallbackError: 'Không thể duyệt giao dịch' }
  );
  if (!json.data) {
    throw new Error('Phản hồi duyệt giao dịch không hợp lệ.');
  }
  return mapTransaction(json.data);
}

export async function rejectAdminTransaction(id: number, note?: string): Promise<TransactionItem> {
  const json = await requestJson<RawTransactionPayload>(
    `${BASE_URL}/admin/transactions/${id}/reject`,
    { method: 'POST', body: JSON.stringify({ note: note?.trim() || undefined }) },
    { fallbackError: 'Không thể từ chối giao dịch' }
  );
  if (!json.data) {
    throw new Error('Phản hồi từ chối giao dịch không hợp lệ.');
  }
  return mapTransaction(json.data);
}

export async function grantAdminEntitlement(payload: {
  userId: number;
  examId?: number;
  packageId?: number;
  durationDays?: number;
  maxAttempts?: number;
  amount?: number;
  note?: string;
}): Promise<UserExamAccessItem[]> {
  const json = await requestJson<RawEntitlementPayload[]>(
    `${BASE_URL}/admin/entitlements/grant`,
    { method: 'POST', body: JSON.stringify(payload) },
    { fallbackError: 'Không thể cấp quyền truy cập đề thi' }
  );
  return Array.isArray(json.data) ? json.data.map(mapEntitlement) : [];
}

export async function revokeAdminEntitlement(payload: {
  userId: number;
  examId: number;
}): Promise<void> {
  await requestVoid(
    `${BASE_URL}/admin/entitlements/revoke`,
    { method: 'POST', body: JSON.stringify(payload) },
    { fallbackError: 'Không thể thu hồi quyền truy cập' }
  );
}

export async function fetchUserEntitlements(userId: number): Promise<UserExamAccessItem[]> {
  const json = await requestJson<RawEntitlementPayload[]>(
    `${BASE_URL}/admin/entitlements/users/${userId}`,
    undefined,
    { fallbackError: `Không thể tải quyền truy cập của người dùng #${userId}` }
  );
  return Array.isArray(json.data) ? json.data.map(mapEntitlement) : [];
}
