import type { RawAdminStatsPayload } from './types';
import { BASE_URL, requestJson } from './client';

export interface AdminStats {
  pendingQuestions: number;
  revenueToday: number;
  errorTickets: number;
  totalExams: number;
  totalUsers: number;
  totalSessionsToday: number;
  sessionsLast7Days: number[];
}

export async function fetchAdminStats(): Promise<AdminStats> {
  const json = await requestJson<RawAdminStatsPayload>(
    `${BASE_URL}/admin/stats`,
    undefined,
    { fallbackError: 'Không thể tải thống kê hệ thống.' }
  );
  const d = json.data;
  if (!d) {
    throw new Error('Phản hồi thống kê hệ thống không hợp lệ.');
  }
  const rawSeries = d.sessions_last_7_days ?? d.sessionsLast7Days;
  return {
    pendingQuestions: Number(d.pending_questions ?? d.pendingQuestions ?? 0),
    revenueToday: Number(d.revenue_today ?? d.revenueToday ?? 0),
    errorTickets: Number(d.error_tickets ?? d.errorTickets ?? 0),
    totalExams: Number(d.total_exams ?? d.totalExams ?? 0),
    totalUsers: Number(d.total_users ?? d.totalUsers ?? 0),
    totalSessionsToday: Number(d.total_sessions_today ?? d.totalSessionsToday ?? 0),
    sessionsLast7Days: Array.isArray(rawSeries) ? rawSeries.map(n => Number(n ?? 0)) : []
  };
}
