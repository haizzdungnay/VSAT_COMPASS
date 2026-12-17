/**
 * Pure formatting and normalization helpers (leaf module — no service imports).
 */

interface FormatDateTimeOptions {
  includeSeconds?: boolean;
  fallback?: string;
}

/**
 * Formats an ISO timestamp string in `vi-VN` locale.
 * Returns `fallback` (default `'—'`) when input is empty or not a valid date.
 */
export function formatDateTime(
  iso?: string | null,
  options?: FormatDateTimeOptions
): string {
  const fallback = options?.fallback ?? '—';
  if (!iso || !iso.trim()) {
    return fallback;
  }
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return fallback;
  }
  const formatOptions: Intl.DateTimeFormatOptions = {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    ...(options?.includeSeconds ? { second: '2-digit' } : {})
  };
  return date.toLocaleString('vi-VN', formatOptions);
}

/**
 * Formats an ISO date string as `dd/MM/yyyy` in `vi-VN` locale.
 */
export function formatDate(iso?: string | null, fallback = '—'): string {
  if (!iso || !iso.trim()) {
    return fallback;
  }
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return fallback;
  }
  return date.toLocaleDateString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric'
  });
}

/**
 * Formats elapsed exam duration in Vietnamese (e.g. `15 phút 30 giây`, `30 phút`, or `'00:00'`).
 */
export function formatSpentTime(totalSeconds?: number | null): string {
  if (
    totalSeconds === null ||
    totalSeconds === undefined ||
    !Number.isFinite(totalSeconds) ||
    totalSeconds <= 0
  ) {
    return '00:00';
  }
  const safeSeconds = Math.floor(totalSeconds);
  const minutes = Math.floor(safeSeconds / 60);
  const seconds = safeSeconds % 60;
  if (minutes > 0 && seconds === 0) {
    return `${minutes} phút`;
  }
  return `${minutes} phút ${seconds} giây`;
}

/**
 * Extracts a clean user-facing error message from an unknown caught value.
 */
export function getErrorMessage(err: unknown, fallback: string): string {
  if (err instanceof Error) {
    const trimmed = err.message.trim();
    if (trimmed.length > 0) {
      return trimmed;
    }
  }
  if (typeof err === 'string') {
    const trimmed = err.trim();
    if (trimmed.length > 0) {
      return trimmed;
    }
  }
  return fallback;
}

/**
 * Normalizes a raw question type string into a canonical uppercase token.
 */
export function normalizeQuestionType(type?: string | null): string {
  if (!type) {
    return '';
  }
  const normalized = type.trim().toUpperCase();
  if (!normalized) {
    return '';
  }
  if (normalized === 'MCQ') {
    return 'SINGLE_CHOICE';
  }
  if (normalized === 'TF') {
    return 'TRUE_FALSE';
  }
  return normalized;
}
