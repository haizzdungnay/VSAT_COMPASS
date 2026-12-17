import type { SaveSessionAnswerPayload, SubmitAnswerPayload } from '../../types/student-cbt';
import { safeStorageGet, safeStorageSet } from './session';

const LOCAL_CBT_ANSWERS_PREFIX = 'vsat_cbt_answers_';
const AUDIO_PLAYS_PREFIX = 'vsat_audio_plays_';

function getLocalStorageSafe(): Storage | undefined {
  return typeof localStorage !== 'undefined' ? localStorage : undefined;
}

function getSessionStorageSafe(): Storage | undefined {
  return typeof sessionStorage !== 'undefined' ? sessionStorage : undefined;
}

function parseStoredRecord<T>(raw: string | null): Record<string, T> {
  if (!raw) return {};
  try {
    const parsed = JSON.parse(raw) as unknown;
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
      ? (parsed as Record<string, T>)
      : {};
  } catch {
    return {};
  }
}

export function getLocalSessionAnswers(sessionId: number): Record<number, SubmitAnswerPayload> {
  const key = `${LOCAL_CBT_ANSWERS_PREFIX}${sessionId}`;
  return parseStoredRecord<SubmitAnswerPayload>(
    safeStorageGet(getLocalStorageSafe(), key)
  ) as Record<number, SubmitAnswerPayload>;
}

export function persistLocalSessionAnswer(
  sessionId: number,
  payload: SaveSessionAnswerPayload
): void {
  const key = `${LOCAL_CBT_ANSWERS_PREFIX}${sessionId}`;
  const storage = getLocalStorageSafe();
  const existing = parseStoredRecord<SaveSessionAnswerPayload>(safeStorageGet(storage, key));
  existing[String(payload.questionId)] = payload;
  safeStorageSet(storage, key, JSON.stringify(existing));
}

export function persistLocalSessionAnswersMap(
  sessionId: number,
  answers: Record<number, SubmitAnswerPayload>
): void {
  safeStorageSet(
    getLocalStorageSafe(),
    `${LOCAL_CBT_ANSWERS_PREFIX}${sessionId}`,
    JSON.stringify(answers)
  );
}

export function readSessionAudioPlaysCache(sessionId: number): Record<string, number> {
  return parseStoredRecord<number>(
    safeStorageGet(getSessionStorageSafe(), `${AUDIO_PLAYS_PREFIX}${sessionId}`)
  );
}

export function writeSessionAudioPlaysCache(
  sessionId: number,
  counts: Record<string, number>
): void {
  safeStorageSet(
    getSessionStorageSafe(),
    `${AUDIO_PLAYS_PREFIX}${sessionId}`,
    JSON.stringify(counts)
  );
}

export function updateSessionAudioPlayCache(
  sessionId: number,
  audioKey: string,
  playCount: number
): void {
  const existing = readSessionAudioPlaysCache(sessionId);
  existing[audioKey] = playCount;
  writeSessionAudioPlaysCache(sessionId, existing);
}
