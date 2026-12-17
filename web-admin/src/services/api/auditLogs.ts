import type { AuditLogItem, PageResult } from '../../types/commerce';
import type { RawPagePayload } from './types';
import { BASE_URL, requestJson, unwrapPageResult } from './client';

interface RawAuditLogPayload {
  id?: number | string;
  actorUserId?: number | null;
  userId?: number | null;
  user_id?: number | null;
  actorEmail?: string | null;
  userEmail?: string | null;
  user_email?: string | null;
  actorFullName?: string | null;
  userFullName?: string | null;
  user_full_name?: string | null;
  action?: string;
  entityType?: string;
  entity_type?: string;
  entityId?: number | null;
  entity_id?: number | null;
  oldValue?: unknown;
  old_value?: unknown;
  newValue?: unknown;
  new_value?: unknown;
  ipAddress?: string | null;
  ip_address?: string | null;
  userAgent?: string | null;
  user_agent?: string | null;
  description?: string | null;
  createdAt?: string | null;
  created_at?: string | null;
}

function mapAuditLogRow(row: RawAuditLogPayload): AuditLogItem {
  return {
    id: Number(row.id ?? 0),
    userId: row.actorUserId ?? row.userId ?? row.user_id ?? null,
    userEmail: row.actorEmail ?? row.userEmail ?? row.user_email ?? null,
    userFullName: row.actorFullName ?? row.userFullName ?? row.user_full_name ?? null,
    action: String(row.action || 'UNKNOWN'),
    entityType: String(row.entityType ?? row.entity_type ?? 'SYSTEM'),
    entityId: row.entityId ?? row.entity_id ?? null,
    oldValue: row.oldValue ?? row.old_value ?? null,
    newValue: row.newValue ?? row.new_value ?? null,
    ipAddress: row.ipAddress ?? row.ip_address ?? null,
    userAgent: row.userAgent ?? row.user_agent ?? null,
    description: row.description ?? null,
    createdAt: row.createdAt ?? row.created_at ?? null
  };
}

export async function fetchAdminAuditLogs(params?: {
  action?: string;
  entityType?: string;
  page?: number;
  size?: number;
}): Promise<PageResult<AuditLogItem>> {
  const page = params?.page ?? 0;
  const size = params?.size ?? 25;
  const qs = new URLSearchParams();
  if (params?.action && params.action !== 'ALL') qs.set('action', params.action);
  if (params?.entityType && params.entityType !== 'ALL') qs.set('entityType', params.entityType);
  qs.set('page', String(page));
  qs.set('size', String(size));

  const json = await requestJson<RawPagePayload<RawAuditLogPayload> | RawAuditLogPayload[]>(
    `${BASE_URL}/admin/audit-logs?${qs.toString()}`,
    undefined,
    { fallbackError: 'Không thể tải nhật ký kiểm toán' }
  );
  return unwrapPageResult(json.data, { page, size, emptyTotalPages: 1 }, mapAuditLogRow);
}
