import type {
  AiExplanationPayload,
  AiExplanationResponse,
  PublicExamSummary,
  PublicExamWindow,
  SaveAnswerResult,
  SaveSessionAnswerPayload,
  SessionAnswerKeysData,
  SessionAudioPlayResponse,
  SessionViolationPayload,
  SessionViolationResponse,
  StartSessionPayload,
  StudentQuestionContent,
  StudentSessionInfo,
  StudentTicketPayload,
  StudentTicketResult,
  SubmitAnswerPayload,
  WeakTopicStat
} from '../../types/student-cbt';
import type { ApiEnvelope, RawPagePayload } from './types';
import { getStoredToken } from './session';
import {
  ApiError,
  BASE_URL,
  authenticatedFetch,
  extractApiError,
  extractApiErrorDetails,
  formatFriendlyNetworkError,
  parseJsonSafely,
  requestJson
} from './client';
import {
  mapAnswerKeyItem,
  mapPublicExamSummary,
  mapPublicExamWindow,
  mapStudentQuestionContent,
  mapStudentSessionInfo,
  type RawPublicExamPayload,
  type RawPublicWindowPayload,
  type RawSessionAnswerItem,
  type RawSessionAnswerKeysPayload,
  type RawSessionPayload,
  type RawStudentQuestionPayload
} from './studentCbtMappers';
import {
  getLocalSessionAnswers,
  persistLocalSessionAnswer,
  persistLocalSessionAnswersMap,
  readSessionAudioPlaysCache,
  updateSessionAudioPlayCache,
  writeSessionAudioPlaysCache
} from './studentCbtStorage';

export { getLocalSessionAnswers };

export async function fetchPublicExams(
  page = 0,
  size = 20
): Promise<{ content: PublicExamSummary[]; totalElements: number }> {
  const json = await requestJson<RawPagePayload<RawPublicExamPayload>>(
    `${BASE_URL}/exams?page=${page}&size=${size}`,
    undefined,
    {
      auth: Boolean(getStoredToken()),
      fallbackError: 'Không thể tải danh sách đề thi'
    }
  );
  const pageData = json.data;
  if (pageData && Array.isArray(pageData.content)) {
    const mapped = pageData.content.map(item => mapPublicExamSummary(item, true));
    return {
      content: mapped,
      totalElements: pageData.totalElements ?? mapped.length
    };
  }
  return { content: [], totalElements: 0 };
}

export async function fetchPublicExamDetail(examId: number): Promise<PublicExamSummary | null> {
  const json = await requestJson<RawPublicExamPayload>(
    `${BASE_URL}/exams/${examId}`,
    undefined,
    {
      auth: Boolean(getStoredToken()),
      fallbackError: 'Không thể tải chi tiết đề thi'
    }
  );
  return json.data ? mapPublicExamSummary(json.data, false) : null;
}

export async function fetchPublicExamWindows(): Promise<PublicExamWindow[]> {
  const json = await requestJson<RawPublicWindowPayload[]>(
    `${BASE_URL}/exam-windows`,
    undefined,
    {
      auth: false,
      fallbackError: 'Không thể tải danh sách ca thi'
    }
  );
  return Array.isArray(json.data) ? json.data.map(mapPublicExamWindow) : [];
}

export async function startStudentSession(
  payload: StartSessionPayload
): Promise<StudentSessionInfo> {
  const apiMode = payload.mode === 'SCHEDULED_MOCK' ? 'MOCK_EXAM' : payload.mode;
  const json = await requestJson<RawSessionPayload>(
    `${BASE_URL}/sessions/start`,
    {
      method: 'POST',
      body: JSON.stringify({ ...payload, mode: apiMode })
    },
    { fallbackError: 'Không thể khởi tạo phiên thi' }
  );
  const info = json.data;
  if (!info) {
    throw new Error('Phản hồi khởi tạo phiên thi từ máy chủ không hợp lệ.');
  }
  return mapStudentSessionInfo(info, {
    examId: info.examId ?? payload.examId,
    mode: info.mode ?? apiMode,
    status: info.status || 'IN_PROGRESS',
    totalQuestions: info.totalQuestions ?? (info.orderedQuestionIds?.length || 0),
    startedAt: info.startedAt || new Date().toISOString(),
    proctoringEnabled: payload.mode === 'SCHEDULED_MOCK'
  });
}

export async function fetchSessionQuestion(
  sessionId: number,
  questionId: number
): Promise<StudentQuestionContent | null> {
  const json = await requestJson<RawStudentQuestionPayload>(
    `${BASE_URL}/sessions/${sessionId}/questions/${questionId}`,
    undefined,
    { fallbackError: `Không thể tải câu hỏi #${questionId}` }
  );
  return json.data ? mapStudentQuestionContent(json.data) : null;
}

export async function saveSessionAnswer(
  sessionId: number,
  payload: SaveSessionAnswerPayload
): Promise<SaveAnswerResult> {
  persistLocalSessionAnswer(sessionId, payload);

  try {
    const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/answers`, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
    if (res.ok) {
      return { ok: true };
    }
    const errMsg = await extractApiError(
      res,
      `Không thể đồng bộ đáp án lên máy chủ (HTTP ${res.status})`
    );
    return { ok: false, error: errMsg };
  } catch (err: unknown) {
    return {
      ok: false,
      error: formatFriendlyNetworkError(err, 'Mất kết nối máy chủ — đáp án đang được lưu cục bộ.')
    };
  }
}

export async function fetchSessionAnswers(
  sessionId: number
): Promise<Record<number, SubmitAnswerPayload>> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/answers`);
    if (res.ok) {
      const json = await parseJsonSafely<ApiEnvelope<RawSessionAnswerItem[]>>(res);
      const list = json?.data;
      if (Array.isArray(list)) {
        const map: Record<number, SubmitAnswerPayload> = {};
        for (const item of list) {
          const qId = item.questionId ?? item.id;
          if (qId) {
            map[qId] = {
              questionId: qId,
              selectedOptionId: item.selectedOptionId,
              answerPayload: item.answerPayload,
              bookmarked: Boolean(item.bookmarked),
              timeSpentSeconds: item.timeSpentSeconds
            };
          }
        }
        persistLocalSessionAnswersMap(sessionId, map);
        return map;
      }
    }
  } catch {
    return getLocalSessionAnswers(sessionId);
  }
  return getLocalSessionAnswers(sessionId);
}

export async function fetchSessionAudioPlays(sessionId: number): Promise<Record<string, number>> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/audio-plays`);
    if (res.ok) {
      const json = await parseJsonSafely<ApiEnvelope<Record<string, number>>>(res);
      const data = json?.data;
      if (data && typeof data === 'object' && !Array.isArray(data)) {
        writeSessionAudioPlaysCache(sessionId, data);
        return data;
      }
    }
  } catch {
    return readSessionAudioPlaysCache(sessionId);
  }
  return readSessionAudioPlaysCache(sessionId);
}

export async function recordSessionAudioPlay(
  sessionId: number,
  audioKey: string
): Promise<SessionAudioPlayResponse> {
  const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/audio-plays`, {
    method: 'POST',
    body: JSON.stringify({ audioKey })
  });

  if (!res.ok) {
    const defaultMsg =
      res.status === 409
        ? 'Đã hết lượt nghe cho phép (409 Conflict)'
        : `Không thể ghi nhận lượt nghe audio (HTTP ${res.status})`;
    const details = await extractApiErrorDetails(res, defaultMsg);
    throw new ApiError(details.message, res.status, details.code);
  }

  const json = await parseJsonSafely<ApiEnvelope<SessionAudioPlayResponse>>(res);
  const result = json?.data;
  if (!result) {
    throw new Error('Phản hồi audio không hợp lệ từ server');
  }

  updateSessionAudioPlayCache(sessionId, result.audioKey || audioKey, result.playCount);
  return result;
}

export async function submitStudentSession(sessionId: number): Promise<StudentSessionInfo> {
  const json = await requestJson<RawSessionPayload>(
    `${BASE_URL}/sessions/${sessionId}/submit`,
    { method: 'POST' },
    { fallbackError: 'Nộp bài thi thất bại' }
  );
  const info = json.data;
  if (!info) {
    throw new Error('Phản hồi nộp bài không hợp lệ từ máy chủ');
  }
  return mapStudentSessionInfo(info, {
    examId: info.examId || 1,
    status: 'SUBMITTED',
    submittedAt: info.submittedAt || new Date().toISOString()
  });
}

export async function fetchStudentSession(sessionId: number): Promise<StudentSessionInfo> {
  const json = await requestJson<RawSessionPayload>(
    `${BASE_URL}/sessions/${sessionId}`,
    undefined,
    { fallbackError: 'Không thể tải kết quả phiên thi' }
  );
  const info = json.data;
  if (!info) {
    throw new Error('Phản hồi phiên thi không hợp lệ');
  }
  return mapStudentSessionInfo(info);
}

export async function fetchSessionAnswerKeys(sessionId: number): Promise<SessionAnswerKeysData> {
  const res = await authenticatedFetch(`${BASE_URL}/sessions/${sessionId}/answer-keys`);
  if (res.status === 403) {
    const details = await extractApiErrorDetails(
      res,
      'Đáp án chưa được công bố theo chính sách ca thi'
    );
    throw new ApiError(details.message, 403, details.code || 'RESULT_NOT_RELEASED');
  }
  if (!res.ok) {
    const details = await extractApiErrorDetails(
      res,
      `Không thể tải đáp án chi tiết (HTTP ${res.status})`
    );
    throw new ApiError(details.message, res.status, details.code);
  }
  const json = await parseJsonSafely<ApiEnvelope<RawSessionAnswerKeysPayload>>(res);
  const data = json?.data;
  const rawQuestions = Array.isArray(data?.questions) ? data.questions : [];
  return {
    sessionId: data?.sessionId ?? sessionId,
    examId: data?.examId ?? 1,
    questions: rawQuestions.map(mapAnswerKeyItem)
  };
}

export async function requestAiExplanation(
  payload: AiExplanationPayload
): Promise<AiExplanationResponse> {
  const json = await requestJson<AiExplanationResponse>(
    `${BASE_URL}/ai/explain`,
    {
      method: 'POST',
      body: JSON.stringify(payload)
    },
    { fallbackError: 'Không thể tải giải thích AI' }
  );
  if (!json.data) {
    throw new Error('Phản hồi giải thích AI không hợp lệ từ máy chủ');
  }
  return json.data;
}

export async function fetchMyWeakTopics(limit = 4): Promise<WeakTopicStat[]> {
  try {
    const res = await authenticatedFetch(`${BASE_URL}/my-stats/weak-topics?limit=${limit}`);
    if (!res.ok) return [];
    const json = await parseJsonSafely<ApiEnvelope<WeakTopicStat[]>>(res);
    return Array.isArray(json?.data) ? json.data : [];
  } catch {
    return [];
  }
}

export async function createStudentTicket(
  payload: StudentTicketPayload
): Promise<StudentTicketResult> {
  const json = await requestJson<StudentTicketResult>(
    `${BASE_URL}/tickets`,
    {
      method: 'POST',
      body: JSON.stringify(payload)
    },
    { fallbackError: 'Gửi phản ánh thất bại' }
  );
  if (!json.data) {
    throw new Error('Phản hồi tạo ticket không hợp lệ từ máy chủ');
  }
  return json.data;
}

export async function reportSessionViolation(
  sessionId: number,
  payload: SessionViolationPayload
): Promise<SessionViolationResponse> {
  const json = await requestJson<SessionViolationResponse>(
    `${BASE_URL}/sessions/${sessionId}/violations`,
    {
      method: 'POST',
      body: JSON.stringify(payload)
    },
    { fallbackError: 'Không thể ghi nhận vi phạm quy chế' }
  );
  if (!json.data) {
    throw new Error('Phản hồi proctoring không hợp lệ từ máy chủ');
  }
  return json.data;
}
