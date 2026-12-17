import type { FullQuestionItem, QuestionPickerItem } from '../../types/exam';
import type {
  ApiEnvelope,
  RawPagePayload,
  RawQuestionPayload,
  RawQuestionPickerPayload
} from './types';
import { getStoredUser } from './session';
import {
  ApiError,
  BASE_URL,
  authenticatedFetch,
  extractApiError,
  extractApiErrorDetails,
  parseJsonSafely,
  requestJson
} from './client';
import {
  buildQuestionPayload,
  mapBankQuestionSummary,
  mapQuestionPickerItem,
  mapReviewQueueItem,
  normalizeFullQuestionItem
} from './questionMappers';

interface ReviewActionResult {
  ok: boolean;
  error?: string;
}

async function executeQuestionReviewAction(
  url: string,
  fallbackPrefix: string,
  body?: Record<string, unknown>
): Promise<ReviewActionResult> {
  try {
    const res = await authenticatedFetch(url, {
      method: 'POST',
      body: body ? JSON.stringify(body) : undefined
    });
    if (res.ok) return { ok: true };
    const message = await extractApiError(res, `${fallbackPrefix} (${res.status})`);
    return { ok: false, error: message };
  } catch (err: unknown) {
    return {
      ok: false,
      error: err instanceof Error ? err.message : 'Lỗi kết nối mạng'
    };
  }
}

export async function fetchBankQuestions(params?: {
  status?: string;
  subjectId?: number;
  questionType?: string;
  q?: string;
}): Promise<FullQuestionItem[]> {
  const currentUser = getStoredUser();
  const isCollaboratorOnly = currentUser?.role?.toUpperCase() === 'COLLABORATOR';

  const query = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') query.append('status', params.status);
  if (params?.subjectId) query.append('subjectId', params.subjectId.toString());
  if (params?.questionType && params.questionType !== 'ALL') {
    query.append('questionType', params.questionType);
  }
  if (params?.q) query.append('q', params.q);

  let res = await authenticatedFetch(
    isCollaboratorOnly
      ? `${BASE_URL}/collaborator/questions?${query.toString()}`
      : `${BASE_URL}/admin/questions/picker?${query.toString()}`
  );
  if (!res.ok && !isCollaboratorOnly && res.status === 403) {
    res = await authenticatedFetch(`${BASE_URL}/collaborator/questions?${query.toString()}`);
  }
  if (!res.ok) {
    const details = await extractApiErrorDetails(
      res,
      `Không thể tải ngân hàng câu hỏi (HTTP ${res.status})`
    );
    throw new ApiError(details.message, res.status, details.code);
  }

  const json = await parseJsonSafely<
    ApiEnvelope<RawPagePayload<RawQuestionPayload> | RawQuestionPayload[]>
  >(res);
  const content = Array.isArray(json?.data) ? json.data : json?.data?.content;
  if (!Array.isArray(content)) {
    return [];
  }
  return content.map(mapBankQuestionSummary);
}

export async function submitQuestionForReview(id: number): Promise<ReviewActionResult> {
  return executeQuestionReviewAction(
    `${BASE_URL}/collaborator/questions/${id}/submit-for-review`,
    'Gửi duyệt thất bại'
  );
}

export async function fetchReviewQueue(params?: {
  status?: string;
  page?: number;
  size?: number;
}): Promise<FullQuestionItem[]> {
  const query = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') query.append('status', params.status);
  query.append('page', (params?.page ?? 0).toString());
  query.append('size', (params?.size ?? 50).toString());

  const json = await requestJson<RawPagePayload<RawQuestionPayload> | RawQuestionPayload[]>(
    `${BASE_URL}/admin/questions?${query.toString()}`,
    undefined,
    { fallbackError: 'Lỗi tải danh sách duyệt.' }
  );
  const content = Array.isArray(json.data) ? json.data : json.data?.content;
  if (!Array.isArray(content)) return [];
  return content.map(mapReviewQueueItem);
}

export async function fetchQuestionDetail(id: number): Promise<FullQuestionItem | null> {
  let res = await authenticatedFetch(`${BASE_URL}/admin/questions/${id}`);
  if (!res.ok) {
    res = await authenticatedFetch(`${BASE_URL}/collaborator/questions/${id}`);
  }
  if (!res.ok) {
    return null;
  }
  const json = await parseJsonSafely<ApiEnvelope<RawQuestionPayload>>(res);
  if (!json?.data) return null;
  return normalizeFullQuestionItem(json.data);
}

export async function approveBankQuestion(
  id: number,
  comment?: string
): Promise<ReviewActionResult> {
  return executeQuestionReviewAction(
    `${BASE_URL}/admin/questions/${id}/approve`,
    'Lỗi phê duyệt',
    comment ? { comment } : undefined
  );
}

export async function rejectBankQuestion(
  id: number,
  comment = 'Không đạt tiêu chuẩn'
): Promise<ReviewActionResult> {
  return executeQuestionReviewAction(
    `${BASE_URL}/admin/questions/${id}/reject`,
    'Lỗi từ chối',
    { comment }
  );
}

export async function requestRevisionBankQuestion(
  id: number,
  comment = 'Cần chỉnh sửa nội dung'
): Promise<ReviewActionResult> {
  return executeQuestionReviewAction(
    `${BASE_URL}/admin/questions/${id}/request-revision`,
    'Lỗi yêu cầu sửa',
    { comment }
  );
}

export async function createBankQuestion(q: Partial<FullQuestionItem>): Promise<FullQuestionItem> {
  const payload = buildQuestionPayload(q, true);
  const res = await authenticatedFetch(`${BASE_URL}/collaborator/questions`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });

  if (res.ok) {
    const json = await parseJsonSafely<ApiEnvelope<RawQuestionPayload>>(res);
    const created = json?.data ?? {};
    return normalizeFullQuestionItem(created, {
      ...q,
      audioUrl: created.audioUrl || created.questionGroup?.audioUrl || payload.audioUrl,
      audioObjectKey: created.questionGroup?.audioObjectKey || payload.audioObjectKey,
      maxPlays: created.maxPlays || payload.maxPlays
    });
  }

  const fallbackMsg =
    res.status === 409
      ? 'Xung đột phiên bản (CONCURRENT_MODIFICATION).'
      : `Không thể tạo câu hỏi (HTTP ${res.status})`;
  const details = await extractApiErrorDetails(res, fallbackMsg);
  const code = details.code || (res.status === 409 ? 'CONCURRENT_MODIFICATION' : undefined);
  throw new ApiError(details.message, res.status, code);
}

export async function updateBankQuestion(
  id: number,
  q: Partial<FullQuestionItem>
): Promise<FullQuestionItem | null> {
  const payload = buildQuestionPayload(q, false);

  let res = await authenticatedFetch(`${BASE_URL}/collaborator/questions/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload)
  });

  if (!res.ok && (res.status === 404 || res.status === 403)) {
    res = await authenticatedFetch(`${BASE_URL}/admin/questions/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload)
    });
  }

  if (res.status === 409) {
    const details = await extractApiErrorDetails(
      res,
      'Xung đột chỉnh sửa đồng thời (CONCURRENT_MODIFICATION). Câu hỏi đã được thay đổi bởi phiên làm việc khác, vui lòng tải lại trang.'
    );
    throw new ApiError(details.message, 409, details.code || 'CONCURRENT_MODIFICATION');
  }

  if (res.ok) {
    const json = await parseJsonSafely<ApiEnvelope<RawQuestionPayload>>(res);
    if (!json?.data) return null;
    return normalizeFullQuestionItem(json.data, q);
  }

  const details = await extractApiErrorDetails(res, `Cập nhật câu hỏi thất bại (${res.status})`);
  throw new ApiError(details.message, res.status, details.code);
}

export async function fetchQuestionPicker(params?: {
  subjectId?: number;
  topicId?: number;
  questionType?: string;
  q?: string;
  page?: number;
  size?: number;
}): Promise<QuestionPickerItem[]> {
  const query = new URLSearchParams();
  if (params?.subjectId) query.append('subjectId', params.subjectId.toString());
  if (params?.topicId) query.append('topicId', params.topicId.toString());
  if (params?.questionType) query.append('questionType', params.questionType);
  if (params?.q) query.append('q', params.q);
  query.append('page', (params?.page ?? 0).toString());
  query.append('size', (params?.size ?? 50).toString());

  const json = await requestJson<
    RawPagePayload<RawQuestionPickerPayload> | RawQuestionPickerPayload[]
  >(`${BASE_URL}/admin/questions/picker?${query.toString()}`, undefined, {
    fallbackError: 'Không thể tải danh sách câu hỏi nguồn.'
  });

  const content = Array.isArray(json.data) ? json.data : json.data?.content;
  if (!Array.isArray(content)) {
    return [];
  }
  return content.map(mapQuestionPickerItem);
}
