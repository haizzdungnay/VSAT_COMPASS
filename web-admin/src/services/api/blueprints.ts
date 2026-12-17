import type { BlueprintItem } from '../../types/exam';
import { BASE_URL, requestJson, requestVoid } from './client';

export async function fetchBlueprints(subjectId?: number): Promise<BlueprintItem[]> {
  const url = subjectId
    ? `${BASE_URL}/admin/blueprints?subjectId=${subjectId}`
    : `${BASE_URL}/admin/blueprints`;
  const json = await requestJson<BlueprintItem[]>(url, undefined, {
    fallbackError: 'Không thể tải danh sách ma trận.'
  });
  return Array.isArray(json.data) ? json.data : [];
}

export async function createBlueprint(payload: Partial<BlueprintItem>): Promise<BlueprintItem> {
  const json = await requestJson<BlueprintItem>(
    `${BASE_URL}/admin/blueprints`,
    {
      method: 'POST',
      body: JSON.stringify(payload)
    },
    { fallbackError: 'Tạo ma trận thất bại.' }
  );
  if (!json.data) {
    throw new Error('Phản hồi tạo ma trận không hợp lệ.');
  }
  return json.data;
}

export async function updateBlueprint(
  id: number,
  payload: Partial<BlueprintItem>
): Promise<BlueprintItem> {
  const json = await requestJson<BlueprintItem>(
    `${BASE_URL}/admin/blueprints/${id}`,
    {
      method: 'PUT',
      body: JSON.stringify(payload)
    },
    { fallbackError: 'Cập nhật ma trận thất bại.' }
  );
  if (!json.data) {
    throw new Error('Phản hồi cập nhật ma trận không hợp lệ.');
  }
  return json.data;
}

export async function deleteBlueprint(id: number): Promise<boolean> {
  await requestVoid(
    `${BASE_URL}/admin/blueprints/${id}`,
    { method: 'DELETE' },
    { fallbackError: 'Không thể xóa ma trận.' }
  );
  return true;
}
