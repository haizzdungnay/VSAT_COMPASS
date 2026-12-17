import type { DeliveryMode, ExamScheduleItem, ResultReleasePolicy } from '../../types/exam';
import { BASE_URL, requestJson, requestVoid } from './client';

export async function fetchSchedules(
  status?: string,
  examId?: number
): Promise<ExamScheduleItem[]> {
  const params = new URLSearchParams();
  if (status && status !== 'ALL') params.set('status', status);
  if (examId) params.set('examId', String(examId));
  const qs = params.toString() ? `?${params.toString()}` : '';

  const json = await requestJson<ExamScheduleItem[]>(
    `${BASE_URL}/admin/exam-windows${qs}`,
    undefined,
    { fallbackError: 'Không thể tải danh sách ca thi.' }
  );
  return Array.isArray(json.data) ? json.data : [];
}

export async function createSchedule(data: {
  examId: number;
  windowCode: string;
  title?: string;
  mode: DeliveryMode;
  startAt?: string;
  endAt?: string;
  gracePeriodMinutes?: number;
  maxAttempts?: number;
  resultPolicy?: ResultReleasePolicy;
  hardStopAtEnd?: boolean;
  allowOffline?: boolean;
}): Promise<ExamScheduleItem> {
  const json = await requestJson<ExamScheduleItem>(
    `${BASE_URL}/admin/exam-windows`,
    {
      method: 'POST',
      body: JSON.stringify(data)
    },
    { fallbackError: 'Lỗi tạo ca thi.' }
  );
  if (!json.data) {
    throw new Error('Phản hồi tạo ca thi không hợp lệ.');
  }
  return json.data;
}

export async function updateScheduleStatus(
  id: number,
  status: 'UPCOMING' | 'RUNNING' | 'CLOSED'
): Promise<ExamScheduleItem> {
  const json = await requestJson<ExamScheduleItem>(
    `${BASE_URL}/admin/exam-windows/${id}/status?status=${status}`,
    { method: 'PATCH' },
    { fallbackError: 'Lỗi đổi trạng thái ca thi.' }
  );
  if (!json.data) {
    throw new Error('Phản hồi đổi trạng thái ca thi không hợp lệ.');
  }
  return json.data;
}

export async function releaseScheduleResults(
  id: number,
  released: boolean
): Promise<ExamScheduleItem> {
  const json = await requestJson<ExamScheduleItem>(
    `${BASE_URL}/admin/exam-windows/${id}/release-results?released=${released}`,
    { method: 'PATCH' },
    { fallbackError: 'Lỗi cập nhật công bố kết quả.' }
  );
  if (!json.data) {
    throw new Error('Phản hồi công bố kết quả không hợp lệ.');
  }
  return json.data;
}

export async function deleteSchedule(id: number): Promise<void> {
  await requestVoid(
    `${BASE_URL}/admin/exam-windows/${id}`,
    { method: 'DELETE' },
    { fallbackError: 'Lỗi xóa ca thi.' }
  );
}
