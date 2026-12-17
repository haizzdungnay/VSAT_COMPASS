import type {
  AdmissionPredictionItem,
  AdmissionPredictionRequest,
  AdmissionPredictionResponse,
  AdmissionTier
} from '../../types/student-cbt';
import { BASE_URL, requestJson } from './client';

interface RawAdmissionItemPayload {
  id?: number | string;
  benchmarkId?: number | string;
  universityCode?: string;
  universityName?: string;
  majorCode?: string;
  majorName?: string;
  subjectCombo?: string;
  year?: number | string;
  cutoffScore?: number | string;
  delta?: number | string;
  tier?: AdmissionTier;
  classification?: AdmissionTier;
  notes?: string | null;
}

interface RawAdmissionPredictionPayload {
  totalScore?: number | string;
  subjectCombo?: string;
  items?: RawAdmissionItemPayload[];
  predictions?: RawAdmissionItemPayload[];
  safeCount?: number | string;
  fitCount?: number | string;
  riskCount?: number | string;
}

export async function predictUniversityAdmission(
  payload: AdmissionPredictionRequest
): Promise<AdmissionPredictionResponse> {
  const json = await requestJson<RawAdmissionPredictionPayload>(
    `${BASE_URL}/admissions/predict`,
    {
      method: 'POST',
      body: JSON.stringify(payload)
    },
    { fallbackError: 'Không thể dự đoán điểm chuẩn đại học' }
  );
  const d = json.data;
  if (!d) {
    throw new Error('Phản hồi dự đoán tuyển sinh không hợp lệ từ máy chủ');
  }

  const rawList = Array.isArray(d.items)
    ? d.items
    : Array.isArray(d.predictions)
      ? d.predictions
      : [];

  const items: AdmissionPredictionItem[] = rawList.map(row => ({
    id: Number(row.id ?? row.benchmarkId ?? 0) || undefined,
    universityCode: String(row.universityCode ?? ''),
    universityName: String(row.universityName ?? ''),
    majorCode: String(row.majorCode ?? ''),
    majorName: String(row.majorName ?? ''),
    subjectCombo: String(row.subjectCombo ?? ''),
    year: Number(row.year ?? 2025),
    cutoffScore: Number(row.cutoffScore ?? 0),
    delta: Number(row.delta ?? 0),
    tier: row.tier || row.classification || 'RISK',
    notes: row.notes ?? null
  }));

  return {
    totalScore: Number(d.totalScore ?? payload.totalScore),
    subjectCombo: typeof d.subjectCombo === 'string' ? d.subjectCombo : payload.subjectCombo,
    items,
    safeCount: Number(d.safeCount ?? items.filter(i => i.tier === 'SAFE').length),
    fitCount: Number(d.fitCount ?? items.filter(i => i.tier === 'FIT').length),
    riskCount: Number(d.riskCount ?? items.filter(i => i.tier === 'RISK').length)
  };
}
