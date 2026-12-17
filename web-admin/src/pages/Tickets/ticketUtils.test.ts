import { describe, expect, it } from 'vitest';
import {
  TICKET_STATUS_OPTIONS,
  formatTicketTransitionLabel,
  getAllowedTicketStatuses,
  getDefaultNextTicketStatus,
  getTicketStatusBadge
} from './ticketUtils';

describe('ticketUtils', () => {
  it('exposes filter options for ALL, OPEN, IN_PROGRESS, and CLOSED', () => {
    expect(TICKET_STATUS_OPTIONS.map((opt) => opt.value)).toEqual([
      'ALL',
      'OPEN',
      'IN_PROGRESS',
      'CLOSED'
    ]);
  });

  it('returns distinct status badges for OPEN, IN_PROGRESS, and CLOSED', () => {
    expect(getTicketStatusBadge('OPEN')).toEqual({
      label: 'Mới tiếp nhận',
      className: 'bg-rose-50 text-rose-700 border-rose-300'
    });
    expect(getTicketStatusBadge('IN_PROGRESS')).toEqual({
      label: 'Đang xử lý',
      className: 'bg-amber-50 text-amber-700 border-amber-300'
    });
    expect(getTicketStatusBadge('CLOSED')).toEqual({
      label: 'Đã đóng',
      className: 'bg-emerald-50 text-emerald-700 border-emerald-300'
    });
  });

  it('enforces monotonic ticket status transitions (OPEN -> IN_PROGRESS/CLOSED, IN_PROGRESS -> CLOSED, CLOSED terminal)', () => {
    expect(getAllowedTicketStatuses('OPEN')).toEqual(['OPEN', 'IN_PROGRESS', 'CLOSED']);
    expect(getAllowedTicketStatuses('IN_PROGRESS')).toEqual(['IN_PROGRESS', 'CLOSED']);
    expect(getAllowedTicketStatuses('CLOSED')).toEqual(['CLOSED']);
    expect(getAllowedTicketStatuses(undefined)).toEqual(['CLOSED']);
  });

  it('selects IN_PROGRESS as default next status for OPEN and CLOSED for non-OPEN statuses', () => {
    expect(getDefaultNextTicketStatus('OPEN')).toBe('IN_PROGRESS');
    expect(getDefaultNextTicketStatus('IN_PROGRESS')).toBe('CLOSED');
    expect(getDefaultNextTicketStatus('CLOSED')).toBe('CLOSED');
  });

  it('formats human-readable Vietnamese transition labels for all ticket statuses', () => {
    expect(formatTicketTransitionLabel('OPEN')).toBe('OPEN (Mới tạo)');
    expect(formatTicketTransitionLabel('IN_PROGRESS')).toBe(
      'IN_PROGRESS (Đang xử lý / Tiếp nhận)'
    );
    expect(formatTicketTransitionLabel('CLOSED')).toBe('CLOSED (Đã giải quyết / Đóng ticket)');
  });
});
