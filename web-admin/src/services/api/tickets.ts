import type { ApiEnvelope, RawPagePayload } from './types';
import {
  BASE_URL,
  authenticatedFetch,
  extractApiError,
  parseJsonSafely,
  requestJson,
  unwrapPageResult
} from './client';

export type TicketStatus = 'OPEN' | 'IN_PROGRESS' | 'CLOSED';

export interface TicketItem {
  id: number;
  questionId: number | null;
  reporterUserId: number;
  message: string;
  status: TicketStatus;
  resolverNote: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TicketPageResult {
  content: TicketItem[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
}

export async function fetchTickets(params?: {
  status?: string;
  page?: number;
  size?: number;
}): Promise<TicketPageResult> {
  const page = params?.page ?? 0;
  const size = params?.size ?? 50;
  const query = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') query.append('status', params.status);
  query.append('page', page.toString());
  query.append('size', size.toString());

  const json = await requestJson<RawPagePayload<TicketItem>>(
    `${BASE_URL}/admin/tickets?${query.toString()}`,
    undefined,
    { fallbackError: 'Lỗi tải danh sách ticket.' }
  );
  return unwrapPageResult(json.data, { page, size, emptyTotalPages: 0 });
}

export async function updateTicket(
  id: number,
  payload: { status: TicketStatus; resolverNote?: string }
): Promise<{ ok: boolean; data?: TicketItem; message?: string }> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/tickets/${id}`, {
      method: 'PATCH',
      body: JSON.stringify(payload)
    });
    if (res.ok) {
      const json = await parseJsonSafely<ApiEnvelope<TicketItem>>(res);
      return { ok: true, data: json?.data, message: 'Cập nhật ticket thành công' };
    }
    const message = await extractApiError(res, `Cập nhật ticket thất bại (${res.status})`);
    return { ok: false, message };
  } catch (err: unknown) {
    return {
      ok: false,
      message: err instanceof Error ? err.message : 'Lỗi kết nối máy chủ'
    };
  }
}
