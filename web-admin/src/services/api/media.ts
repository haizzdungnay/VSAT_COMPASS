import type { QuestionImportResult } from '../../types/exam';
import type { ApiEnvelope } from './types';
import {
  ApiError,
  BASE_URL,
  authenticatedFetch,
  extractApiErrorDetails,
  parseJsonSafely
} from './client';

interface MediaUploadResult {
  objectKey: string;
  url?: string | null;
  previewUrl?: string | null;
  visibility: 'PUBLIC' | 'PRIVATE';
  category: 'QUESTION_IMAGE' | 'EXAM_AUDIO' | 'AVATAR';
  contentType: string;
  sizeBytes: number;
  expiresInSeconds?: number;
}

export async function uploadAvatarFile(file: File): Promise<MediaUploadResult> {
  const formData = new FormData();
  formData.append('file', file);

  const res = await authenticatedFetch(`${BASE_URL}/media/avatar`, {
    method: 'POST',
    body: formData
  });

  if (res.ok) {
    const json = await parseJsonSafely<ApiEnvelope<MediaUploadResult>>(res);
    if (!json?.data) {
      throw new Error('Phản hồi tải ảnh đại diện không hợp lệ.');
    }
    return json.data;
  }

  if (res.status === 404) {
    return uploadMediaFile(file, 'AVATAR');
  }

  const details = await extractApiErrorDetails(res, `Tải ảnh đại diện thất bại (HTTP ${res.status})`);
  throw new ApiError(details.message, res.status, details.code);
}

export async function uploadMediaFile(
  file: File,
  category: 'QUESTION_IMAGE' | 'EXAM_AUDIO' | 'AVATAR' = 'QUESTION_IMAGE'
): Promise<MediaUploadResult> {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('category', category);

  let res = await authenticatedFetch(`${BASE_URL}/collaborator/media/upload`, {
    method: 'POST',
    body: formData
  });

  if (!res.ok && (res.status === 403 || res.status === 404)) {
    res = await authenticatedFetch(`${BASE_URL}/admin/media/upload`, {
      method: 'POST',
      body: formData
    });
  }

  if (!res.ok) {
    const details = await extractApiErrorDetails(res, `Tải tệp media thất bại (HTTP ${res.status})`);
    throw new ApiError(details.message, res.status, details.code);
  }

  const json = await parseJsonSafely<ApiEnvelope<MediaUploadResult>>(res);
  if (!json?.data) {
    throw new Error('Phản hồi tải tệp media không hợp lệ.');
  }
  return json.data;
}

export async function uploadQuestionFile(
  file: File,
  dryRun = true
): Promise<QuestionImportResult> {
  const formData = new FormData();
  formData.append('file', file);

  const res = await authenticatedFetch(`${BASE_URL}/admin/questions/import?dryRun=${dryRun}`, {
    method: 'POST',
    body: formData
  });

  if (!res.ok) {
    const details = await extractApiErrorDetails(res, `Import file thất bại (HTTP ${res.status})`);
    throw new ApiError(details.message, res.status, details.code);
  }

  const json = await parseJsonSafely<ApiEnvelope<QuestionImportResult>>(res);
  if (!json?.data) {
    throw new Error('Phản hồi import câu hỏi không hợp lệ.');
  }
  return json.data;
}

export async function downloadImportTemplate(): Promise<Blob> {
  const res = await authenticatedFetch(`${BASE_URL}/admin/questions/import/template`, {
    method: 'GET'
  });

  if (!res.ok) {
    const details = await extractApiErrorDetails(
      res,
      `Không thể tải tệp mẫu import (HTTP ${res.status})`
    );
    throw new ApiError(details.message, res.status, details.code);
  }

  return await res.blob();
}
