import type { TicketStatus } from '../../services/api';

export const TICKET_STATUS_OPTIONS: Array<{ value: string; label: string }> = [
  { value: 'ALL', label: 'Tất cả trạng thái' },
  { value: 'OPEN', label: 'Mới tiếp nhận' },
  { value: 'IN_PROGRESS', label: 'Đang xử lý' },
  { value: 'CLOSED', label: 'Đã giải quyết' }
];

export interface TicketStatusBadge {
  label: string;
  className: string;
}

export function getTicketStatusBadge(status: TicketStatus): TicketStatusBadge {
  switch (status) {
    case 'OPEN':
      return {
        label: 'Mới tiếp nhận',
        className: 'bg-rose-50 text-rose-700 border-rose-300'
      };
    case 'IN_PROGRESS':
      return {
        label: 'Đang xử lý',
        className: 'bg-amber-50 text-amber-700 border-amber-300'
      };
    case 'CLOSED':
    default:
      return {
        label: 'Đã đóng',
        className: 'bg-emerald-50 text-emerald-700 border-emerald-300'
      };
  }
}

export function getAllowedTicketStatuses(status?: TicketStatus): TicketStatus[] {
  if (status === 'OPEN') {
    return ['OPEN', 'IN_PROGRESS', 'CLOSED'];
  }
  if (status === 'IN_PROGRESS') {
    return ['IN_PROGRESS', 'CLOSED'];
  }
  return ['CLOSED'];
}

export function getDefaultNextTicketStatus(status: TicketStatus): TicketStatus {
  return status === 'OPEN' ? 'IN_PROGRESS' : 'CLOSED';
}

export function formatTicketTransitionLabel(status: TicketStatus): string {
  switch (status) {
    case 'OPEN':
      return 'OPEN (Mới tạo)';
    case 'IN_PROGRESS':
      return 'IN_PROGRESS (Đang xử lý / Tiếp nhận)';
    case 'CLOSED':
    default:
      return 'CLOSED (Đã giải quyết / Đóng ticket)';
  }
}
