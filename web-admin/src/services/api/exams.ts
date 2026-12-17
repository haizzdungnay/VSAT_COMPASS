import type {
  ExamDetail,
  ExamItem,
  ExamPricingType,
  ExamQuestionDetail,
  ExamVariantItem
} from '../../types/exam';
import { getExpectedVsatDuration } from '../../types/exam';
import type {
  ApiEnvelope,
  MatrixGenerationResult,
  RawExamPayload,
  RawPagePayload
} from './types';
import { getSubjectNameById } from './subjectCatalog';
import {
  ApiError,
  BASE_URL,
  authenticatedFetch,
  extractApiErrorDetails,
  parseJsonSafely,
  requestJson,
  requestVoid
} from './client';

export type { MatrixGenerationResult };

function resolveExamPricing(
  pricingType?: ExamPricingType,
  price?: number
): { pricingType: ExamPricingType; price: number } {
  const resolvedPricingType: ExamPricingType = pricingType || 'FREE';
  const resolvedPrice = resolvedPricingType === 'FREE' ? 0 : Math.max(0, Number(price ?? 0));
  return { pricingType: resolvedPricingType, price: resolvedPrice };
}

function mapExamItem(item: RawExamPayload): ExamItem {
  const subjectId = item.subjectId || 1;
  return {
    id: item.id,
    examCode: item.examCode || `VSAT_${item.id}`,
    title: item.title || '',
    subjectId,
    subjectName: getSubjectNameById(subjectId),
    questionCount: item.questionCount ?? 0,
    durationMinutes: item.durationMinutes || getExpectedVsatDuration(subjectId),
    difficulty: item.difficulty || 'MEDIUM',
    pricingType: item.pricingType || 'FREE',
    price: item.price !== undefined && item.price !== null ? Number(item.price) : 0,
    status: item.status || 'DRAFT',
    tags: item.tags || 'vsat,2026',
    totalAttempts: item.totalAttempts || 0,
    avgScore: item.avgScore || 0,
    lockVersion: item.lockVersion ?? 0,
    updatedAt: item.updatedAt ? item.updatedAt.substring(0, 10) : ''
  };
}

export async function fetchExams(params?: {
  status?: string;
  subjectId?: number;
  page?: number;
  size?: number;
}): Promise<ExamItem[]> {
  const searchParams = new URLSearchParams();
  if (params?.status && params.status !== 'ALL') searchParams.append('status', params.status);
  if (params?.subjectId) searchParams.append('subjectId', params.subjectId.toString());
  searchParams.append('page', (params?.page ?? 0).toString());
  searchParams.append('size', (params?.size ?? 50).toString());

  const json = await requestJson<RawPagePayload<RawExamPayload> | RawExamPayload[]>(
    `${BASE_URL}/admin/exams?${searchParams.toString()}`,
    undefined,
    { fallbackError: 'Không thể tải danh sách đề thi.' }
  );
  const content = Array.isArray(json.data) ? json.data : json.data?.content;
  if (!Array.isArray(content)) {
    return [];
  }
  return content.map(mapExamItem);
}

export async function fetchExamDetail(id: number): Promise<ExamDetail | null> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${id}`);
    if (!res.ok) return null;
    const json = await parseJsonSafely<ApiEnvelope<RawExamPayload>>(res);
    const item = json?.data;
    if (!item) return null;

    const subjectId = item.subjectId ?? 1;
    return {
      id: item.id,
      examCode: item.examCode || `VSAT_${item.id}`,
      title: item.title || '',
      subjectId,
      subjectName: getSubjectNameById(subjectId),
      description: item.description,
      questionCount: item.questionCount ?? 0,
      durationMinutes: item.durationMinutes ?? getExpectedVsatDuration(subjectId),
      difficulty: item.difficulty || 'MEDIUM',
      pricingType: item.pricingType || 'FREE',
      price: item.price !== undefined && item.price !== null ? Number(item.price) : 0,
      status: item.status || 'DRAFT',
      tags: item.tags,
      scoringProfileCode: item.scoringProfileCode || 'VSAT_2026_DRAFT_SPEC_150',
      lockVersion: item.lockVersion ?? 0,
      updatedAt: item.updatedAt ? item.updatedAt.substring(0, 10) : undefined
    };
  } catch {
    return null;
  }
}

export async function createExam(exam: Partial<ExamDetail>): Promise<ExamDetail> {
  const { pricingType, price } = resolveExamPricing(exam.pricingType, exam.price);
  const subjectId = exam.subjectId || 1;
  const payload = {
    examCode: exam.examCode || `VSAT_2026_${Date.now() % 100000}`,
    title: exam.title || 'Đề thi thử V-SAT 2026',
    subjectId,
    description: exam.description || 'Đề thi chuẩn hóa V-SAT 2026',
    durationMinutes:
      exam.durationMinutes || getExpectedVsatDuration(subjectId, exam.subjectName, exam.examCode),
    difficulty: exam.difficulty || 'HARD',
    pricingType,
    price,
    tags: exam.tags || 'vsat,2026',
    scoringProfileCode: exam.scoringProfileCode
  };

  const json = await requestJson<RawExamPayload>(
    `${BASE_URL}/admin/exams`,
    { method: 'POST', body: JSON.stringify(payload) },
    { fallbackError: 'Không thể tạo đề thi.' }
  );
  const created = json.data;
  if (!created) {
    throw new Error('Phản hồi tạo đề thi không hợp lệ.');
  }
  return {
    ...exam,
    id: created.id,
    examCode: created.examCode || payload.examCode,
    title: created.title || payload.title,
    subjectId: created.subjectId ?? payload.subjectId,
    subjectName: exam.subjectName ?? getSubjectNameById(created.subjectId ?? payload.subjectId),
    durationMinutes: created.durationMinutes ?? payload.durationMinutes,
    difficulty: created.difficulty || payload.difficulty,
    pricingType: created.pricingType || pricingType,
    price: created.price !== undefined && created.price !== null ? Number(created.price) : price,
    status: created.status || 'DRAFT',
    questionCount: created.questionCount ?? 0,
    lockVersion: created.lockVersion ?? 0,
    scoringProfileCode: created.scoringProfileCode || exam.scoringProfileCode
  };
}

export async function updateExam(id: number, exam: Partial<ExamDetail>): Promise<ExamDetail | null> {
  const { pricingType, price } = resolveExamPricing(exam.pricingType, exam.price);
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${id}`, {
    method: 'PUT',
    body: JSON.stringify({
      title: exam.title,
      subjectId: exam.subjectId,
      description: exam.description,
      durationMinutes: exam.durationMinutes,
      difficulty: exam.difficulty,
      pricingType,
      price,
      tags: exam.tags,
      scoringProfileCode: exam.scoringProfileCode,
      lockVersion: exam.lockVersion
    })
  });

  if (res.status === 409) {
    const details = await extractApiErrorDetails(
      res,
      'Xung đột chỉnh sửa đồng thời (CONCURRENT_MODIFICATION). Đề thi đã được người khác cập nhật trước đó, vui lòng tải lại trang.'
    );
    throw new ApiError(details.message, 409, details.code || 'CONCURRENT_MODIFICATION');
  }
  if (!res.ok) {
    const details = await extractApiErrorDetails(res, `Không thể cập nhật đề thi (HTTP ${res.status})`);
    throw new ApiError(details.message, res.status, details.code);
  }

  const json = await parseJsonSafely<ApiEnvelope<RawExamPayload>>(res);
  const updated = json?.data;
  if (!updated) return null;

  const subjectId = updated.subjectId ?? exam.subjectId ?? 1;
  return {
    ...exam,
    id: updated.id ?? id,
    examCode: updated.examCode ?? exam.examCode ?? `VSAT_${id}`,
    title: updated.title ?? exam.title ?? '',
    subjectId,
    subjectName: getSubjectNameById(subjectId),
    questionCount: updated.questionCount ?? exam.questionCount ?? 0,
    durationMinutes: updated.durationMinutes ?? exam.durationMinutes ?? 90,
    difficulty: updated.difficulty ?? exam.difficulty ?? 'MEDIUM',
    pricingType: updated.pricingType || pricingType,
    price: updated.price !== undefined && updated.price !== null ? Number(updated.price) : price,
    status: updated.status ?? exam.status ?? 'DRAFT',
    lockVersion: updated.lockVersion ?? (exam.lockVersion ?? 0) + 1,
    scoringProfileCode: updated.scoringProfileCode || exam.scoringProfileCode
  };
}

export async function discardDraftExam(id: number): Promise<void> {
  await requestVoid(
    `${BASE_URL}/admin/exams/${id}`,
    { method: 'DELETE' },
    { fallbackError: 'Không thể xóa bản nháp đề thi.' }
  );
}

export async function publishExam(id: number): Promise<boolean> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${id}/publish`, {
    method: 'POST'
  });
  if (!res.ok) {
    if (res.status === 403) {
      throw new ApiError('Chỉ Quản trị cấp cao mới được phát hành đề', 403);
    }
    const details = await extractApiErrorDetails(res, `Lỗi phát hành đề thi (HTTP ${res.status})`);
    throw new ApiError(details.message, res.status, details.code);
  }
  return true;
}

export async function submitExamForReview(id: number): Promise<boolean> {
  await requestVoid(
    `${BASE_URL}/admin/exams/${id}/submit-review`,
    { method: 'POST' },
    { fallbackError: 'Lỗi gửi duyệt đề thi.' }
  );
  return true;
}

export async function fetchExamQuestions(examId: number): Promise<ExamQuestionDetail[]> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/admin/exams/${examId}/questions`);
    if (!res.ok) return [];
    const json = await parseJsonSafely<ApiEnvelope<ExamQuestionDetail[]>>(res);
    return Array.isArray(json?.data) ? json.data : [];
  } catch {
    return [];
  }
}

export async function addQuestionToExam(examId: number, questionId: number): Promise<boolean> {
  await requestVoid(
    `${BASE_URL}/admin/exams/${examId}/questions`,
    {
      method: 'POST',
      body: JSON.stringify({ questionId })
    },
    { fallbackError: 'Không thể thêm câu hỏi vào đề.' }
  );
  return true;
}

export async function removeQuestionFromExam(examId: number, questionId: number): Promise<boolean> {
  await requestVoid(
    `${BASE_URL}/admin/exams/${examId}/questions/${questionId}`,
    { method: 'DELETE' },
    { fallbackError: 'Không thể xóa câu hỏi khỏi đề.' }
  );
  return true;
}

export async function generateByMatrix(
  examId: number,
  blueprintId = 1,
  variantCount = 4,
  maxExposureRate = 0.3
): Promise<MatrixGenerationResult> {
  const json = await requestJson<MatrixGenerationResult>(
    `${BASE_URL}/admin/exams/${examId}/generate-by-matrix`,
    {
      method: 'POST',
      body: JSON.stringify({ blueprintId, variantCount, maxExposureRate })
    },
    { fallbackError: 'Không thể sinh đề theo ma trận.' }
  );
  return json.data ?? {};
}

export async function fetchExamVariants(examId: number): Promise<ExamVariantItem[]> {
  const json = await requestJson<ExamVariantItem[]>(
    `${BASE_URL}/admin/exams/${examId}/variants`,
    undefined,
    { fallbackError: 'Không thể tải mã đề hoán vị.' }
  );
  return Array.isArray(json.data) ? json.data : [];
}

export async function generateExamVariants(
  examId: number,
  config?: {
    variantCount?: number;
    shuffleQuestions?: boolean;
    shuffleMcq?: boolean;
    shuffleMatching?: boolean;
    randomSeed?: string;
  }
): Promise<ExamVariantItem[]> {
  const json = await requestJson<ExamVariantItem[]>(
    `${BASE_URL}/admin/exams/${examId}/variants/generate`,
    {
      method: 'POST',
      body: JSON.stringify(config || { variantCount: 4 })
    },
    { fallbackError: 'Không thể sinh mã đề hoán vị.' }
  );
  return Array.isArray(json.data) ? json.data : [];
}
