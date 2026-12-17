import type { StudentSessionInfo } from '../types/student-cbt';
import type { PackageType, PaymentOrderItem, TransactionStatus } from '../types/commerce';

/**
 * Computes accurate remaining CBT seconds from session.deadlineAt or
 * session.startedAt + durationMinutes * 60 so page reloads never reset the clock.
 */
export function computeRemainingSeconds(
  session: Pick<StudentSessionInfo, 'startedAt' | 'deadlineAt'>,
  durationMinutes: number,
  nowMs: number = Date.now()
): number {
  const safeDurationSecs = Math.max(0, Math.round((durationMinutes || 60) * 60));

  if (session.deadlineAt) {
    const deadlineMs = Date.parse(session.deadlineAt);
    if (!Number.isNaN(deadlineMs)) {
      return Math.max(0, Math.floor((deadlineMs - nowMs) / 1000));
    }
  }

  if (session.startedAt) {
    const startedMs = Date.parse(session.startedAt);
    if (!Number.isNaN(startedMs)) {
      const computedDeadline = startedMs + safeDurationSecs * 1000;
      const remaining = Math.floor((computedDeadline - nowMs) / 1000);
      return Math.max(0, Math.min(safeDurationSecs, remaining));
    }
  }

  return safeDurationSecs;
}

/**
 * Formats seconds as mm:ss or hh:mm:ss.
 */
export function formatCountdown(secs: number): string {
  const safe = Math.max(0, Math.floor(secs));
  const hours = Math.floor(safe / 3600);
  const m = Math.floor((safe % 3600) / 60);
  const s = safe % 60;
  if (hours > 0) {
    return `${String(hours).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  }
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}

/**
 * Merges local audio play counts with server-authoritative counts so server wins.
 */
export function mergeAudioPlayCounts(
  localPlays: Record<string, number>,
  serverPlays: Record<string, number>
): Record<string, number> {
  return {
    ...localPlays,
    ...serverPlays
  };
}

/**
 * Formats VND currency nicely in Vietnamese locale.
 */
export function formatVnd(amount?: number | null): string {
  const n = Number(amount ?? 0);
  if (!Number.isFinite(n) || n <= 0) return 'Miễn phí';
  return `${Math.round(n).toLocaleString('vi-VN')}đ`;
}

export function formatVndStrict(amount?: number | null): string {
  const n = Number(amount ?? 0);
  if (!Number.isFinite(n)) return '0đ';
  return `${Math.round(n).toLocaleString('vi-VN')}đ`;
}

export function computeDiscountPercent(price?: number | null, originalPrice?: number | null): number {
  const p = Number(price ?? 0);
  const orig = Number(originalPrice ?? 0);
  if (!Number.isFinite(p) || !Number.isFinite(orig) || orig <= 0 || p >= orig) {
    return 0;
  }
  return Math.round(((orig - p) / orig) * 100);
}

export function getOrderQrUrl(order?: PaymentOrderItem | null): string | null {
  if (!order) return null;
  return order.qrImageUrl || order.qrUrl || null;
}

export function isPaymentOrderCompleted(status?: TransactionStatus | string | null): boolean {
  const normalized = String(status || '').toUpperCase();
  return normalized === 'COMPLETED' || normalized === 'SUCCESS';
}

export function formatPackageTypeVi(type?: PackageType | string | null): string {
  switch (type) {
    case 'SINGLE_EXAM': return 'Đề lẻ';
    case 'SUBJECT_PACK': return 'Gói theo môn';
    case 'COMBO_PACK': return 'Combo tổ hợp';
    case 'SUBSCRIPTION': return 'Gói hội viên VIP';
    default: return type || 'Gói ôn thi';
  }
}

export function formatTransactionStatusVi(status?: TransactionStatus | string | null): {
  label: string;
  badgeClass: string;
} {
  switch (String(status || '').toUpperCase()) {
    case 'COMPLETED':
    case 'SUCCESS':
      return { label: 'Thành công', badgeClass: 'bg-emerald-100 text-emerald-800 border-emerald-200' };
    case 'PENDING':
      return { label: 'Chờ thanh toán', badgeClass: 'bg-amber-100 text-amber-800 border-amber-200' };
    case 'MANUAL_REVIEW':
      return { label: 'Chờ đối soát', badgeClass: 'bg-sky-100 text-sky-800 border-sky-200' };
    case 'FAILED':
      return { label: 'Đã hủy / Thất bại', badgeClass: 'bg-rose-100 text-rose-800 border-rose-200' };
    case 'EXPIRED':
      return { label: 'Hết hạn', badgeClass: 'bg-slate-100 text-slate-700 border-slate-200' };
    case 'REFUNDED':
      return { label: 'Đã hoàn tiền', badgeClass: 'bg-teal-100 text-teal-800 border-teal-200' };
    default:
      return { label: String(status || 'Không rõ'), badgeClass: 'bg-surface-container-high text-on-surface-variant border-outline-variant/40' };
  }
}

export function formatRoleLabelVi(role?: string | null): string {
  switch (String(role || '').toUpperCase()) {
    case 'SUPER_ADMIN':
      return 'Quản trị cấp cao';
    case 'CONTENT_ADMIN':
    case 'ADMIN':
      return 'Quản trị học thuật';
    case 'COLLABORATOR':
      return 'Cộng tác viên';
    case 'STUDENT':
    case 'STUDENT_CBT':
    default:
      return 'Thí sinh';
  }
}

export function formatResultPolicyVi(policy?: string | null): string {
  switch (String(policy || '').toUpperCase()) {
    case 'IMMEDIATE':
    case 'IMMEDIATE_FULL':
      return 'Công bố ngay sau khi nộp';
    case 'IMMEDIATE_SCORE':
      return 'Công bố điểm ngay (ẩn đáp án chi tiết)';
    case 'AFTER_WINDOW_CLOSED':
    case 'AFTER_WINDOW_FULL':
    case 'AFTER_WINDOW':
      return 'Công bố sau khi kết thúc ca thi';
    case 'AFTER_WINDOW_SCORE':
      return 'Công bố điểm sau ca thi';
    case 'MANUAL':
      return 'Công bố theo duyệt của quản trị viên';
    case 'RESTRICTED':
    default:
      return 'Tạm khóa theo quy định ca thi';
  }
}

export function validatePasswordStrength(password: string): string | null {
  if (!password || password.length < 8) {
    return 'Mật khẩu phải có ít nhất 8 ký tự.';
  }
  if (password.length > 100) {
    return 'Mật khẩu tối đa 100 ký tự.';
  }
  if (!/^(?=.*[a-zA-Z])(?=.*[0-9]).+$/.test(password)) {
    return 'Mật khẩu phải bao gồm cả chữ cái và chữ số.';
  }
  return null;
}
