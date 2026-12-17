import { SUBJECTS } from '../../services/api';

export function getDefaultScheduleTimes(): { start: string; end: string } {
  const tomorrow = new Date();
  tomorrow.setDate(tomorrow.getDate() + 1);
  const yyyy = tomorrow.getFullYear();
  const mm = String(tomorrow.getMonth() + 1).padStart(2, '0');
  const dd = String(tomorrow.getDate()).padStart(2, '0');
  return {
    start: `${yyyy}-${mm}-${dd}T08:00`,
    end: `${yyyy}-${mm}-${dd}T10:00`
  };
}

export function getSubjectWindowPrefix(subjectId?: number): string {
  const match = SUBJECTS.find((s) => s.id === subjectId);
  if (!match) return 'VSAT';
  return match.code === 'MATH' ? 'TOAN' : match.code;
}

export function generateUniqueWindowCode(subjectId?: number): string {
  const prefix = getSubjectWindowPrefix(subjectId);
  const stamp = String(Date.now()).slice(-4);
  const rand = Math.floor(10 + Math.random() * 90);
  return `CA_VSAT_${prefix}_${stamp}${rand}`;
}

export interface ScheduleTimeValidationResult {
  valid: boolean;
  startIso?: string;
  endIso?: string;
  error?: string;
}

export function validateScheduleTimes(
  startAt: string,
  endAt: string
): ScheduleTimeValidationResult {
  const startMs = Date.parse(startAt);
  const endMs = Date.parse(endAt);
  if (Number.isNaN(startMs) || Number.isNaN(endMs)) {
    return {
      valid: false,
      error: 'Vui lòng chọn đầy đủ thời gian mở ca và thời gian đóng ca hợp lệ.'
    };
  }
  if (endMs <= startMs) {
    return {
      valid: false,
      error: 'Thời gian đóng ca phải sau thời gian mở ca.'
    };
  }
  return {
    valid: true,
    startIso: new Date(startMs).toISOString(),
    endIso: new Date(endMs).toISOString()
  };
}
