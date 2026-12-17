import type { ScoringProfileItem, SubjectTopicItem } from '../../types/exam';
import type { ApiEnvelope, RawSubjectItem, RawSubjectTopicPayload } from './types';
import { BASE_URL, parseJsonSafely, requestJson, safeFetch } from './client';
import { SUBJECTS, getSubjectNameById, type SubjectCatalogItem } from './subjectCatalog';

export { SUBJECTS, getSubjectNameById };
export type { SubjectCatalogItem };

export async function fetchSubjects(): Promise<RawSubjectItem[]> {
  try {
    const res = await safeFetch(`${BASE_URL}/subjects`, {
      headers: { Accept: 'application/json' }
    });
    if (res.ok) {
      const json = await parseJsonSafely<ApiEnvelope<RawSubjectItem[]>>(res);
      if (Array.isArray(json?.data) && json.data.length > 0) {
        return json.data;
      }
    }
  } catch {
    return SUBJECTS.map(subject => ({ ...subject }));
  }
  return SUBJECTS.map(subject => ({ ...subject }));
}

export async function fetchSubjectTopics(subjectId: number): Promise<SubjectTopicItem[]> {
  try {
    const res = await safeFetch(`${BASE_URL}/subjects/${subjectId}/topics`, {
      headers: { Accept: 'application/json' }
    });
    if (!res.ok) return [];
    const json = await parseJsonSafely<ApiEnvelope<RawSubjectTopicPayload[]>>(res);
    const list = json?.data;
    if (!Array.isArray(list)) return [];
    return list.map(topic => ({
      id: Number(topic.id),
      subjectId: Number(topic.subjectId ?? subjectId),
      code: topic.code,
      name: topic.name || `Chủ đề #${topic.id}`
    }));
  } catch {
    return [];
  }
}

export async function fetchScoringProfiles(): Promise<ScoringProfileItem[]> {
  const json = await requestJson<ScoringProfileItem[]>(
    `${BASE_URL}/admin/scoring-profiles`,
    undefined,
    { fallbackError: 'Không thể tải danh sách barem chấm điểm.' }
  );
  return Array.isArray(json.data) ? json.data : [];
}
