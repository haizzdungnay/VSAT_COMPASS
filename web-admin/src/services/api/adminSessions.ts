import type { AdminSessionDetail, AdminSessionSummary } from '../../types/exam';
import type { RawPagePayload } from './types';
import {
  ApiError,
  BASE_URL,
  authenticatedFetch,
  extractApiErrorDetails,
  requestJson,
  triggerBlobDownload,
  unwrapPageResult
} from './client';

export interface AdminSessionPageResult {
  content: AdminSessionSummary[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export async function fetchAdminSessions(params: {
  examWindowId?: number;
  examId?: number;
  status?: string;
  minViolations?: number;
  q?: string;
  page?: number;
  size?: number;
}): Promise<AdminSessionPageResult> {
  const page = params.page ?? 0;
  const size = params.size ?? 20;
  const qs = new URLSearchParams();
  if (params.examWindowId) qs.set('examWindowId', String(params.examWindowId));
  if (params.examId) qs.set('examId', String(params.examId));
  if (params.status && params.status !== 'ALL') qs.set('status', params.status);
  if (params.minViolations && params.minViolations > 0) {
    qs.set('minViolations', String(params.minViolations));
  }
  if (params.q && params.q.trim()) qs.set('q', params.q.trim());
  qs.set('page', String(page));
  qs.set('size', String(size));

  const json = await requestJson<RawPagePayload<AdminSessionSummary>>(
    `${BASE_URL}/admin/sessions?${qs.toString()}`,
    undefined,
    { fallbackError: 'Không thể tải danh sách phiên thi.' }
  );

  const unwrapped = unwrapPageResult(json.data, { page, size, emptyTotalPages: 0 });
  return {
    content: unwrapped.content,
    totalElements: unwrapped.totalElements,
    totalPages: unwrapped.totalPages,
    number: unwrapped.page,
    size: unwrapped.size
  };
}

export async function fetchAdminSessionDetail(id: number): Promise<AdminSessionDetail> {
  const json = await requestJson<AdminSessionDetail>(
    `${BASE_URL}/admin/sessions/${id}`,
    undefined,
    { fallbackError: 'Không thể tải chi tiết phiên thi.' }
  );
  if (!json.data) {
    throw new Error('Phản hồi chi tiết phiên thi không hợp lệ.');
  }
  return json.data;
}

export async function exportAdminSessions(params: {
  format: 'xlsx' | 'csv';
  examWindowId?: number;
  examId?: number;
  status?: string;
}): Promise<void> {
  const qs = new URLSearchParams();
  qs.set('format', params.format);
  if (params.examWindowId) qs.set('examWindowId', String(params.examWindowId));
  if (params.examId) qs.set('examId', String(params.examId));
  if (params.status && params.status !== 'ALL') qs.set('status', params.status);

  const res = await authenticatedFetch(`${BASE_URL}/admin/sessions/export?${qs.toString()}`);
  if (!res.ok) {
    const details = await extractApiErrorDetails(
      res,
      `Xuất bảng điểm thất bại (HTTP ${res.status})`
    );
    throw new ApiError(details.message, res.status, details.code);
  }
  const blob = await res.blob();
  triggerBlobDownload(blob, `vsat_sessions_export.${params.format}`);
}
