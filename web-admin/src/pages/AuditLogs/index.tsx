import React, { useCallback, useEffect, useState } from 'react';
import type { AuditLogItem } from '../../types/commerce';
import { fetchAdminAuditLogs } from '../../services/api';

const ACTION_OPTIONS = [
  'ALL',
  'ASSIGN_ROLE',
  'REVOKE_ROLE',
  'APPROVE_TX',
  'REJECT_TX',
  'GRANT_ACCESS',
  'REVOKE_ACCESS',
  'PACKAGE_CREATE',
  'PACKAGE_UPDATE',
  'PUBLISH',
  'UNPUBLISH',
  'RELEASE_RESULTS',
  'LOCK',
  'UNLOCK',
  'LOGIN',
  'LOGIN_FAILED',
  'LOGOUT',
  'PASSWORD_CHANGE',
  'PASSWORD_RESET',
  'DELETE_ACCOUNT',
  'MEDIA_UPLOAD',
  'CREATE',
  'UPDATE',
  'DELETE',
  'APPROVE',
  'REJECT',
  'IMPORT',
  'ROLLBACK'
];

const ENTITY_OPTIONS = [
  'ALL',
  'EXAM_PACKAGE',
  'USER_EXAM_ACCESS',
  'TRANSACTION',
  'USER',
  'EXAM',
  'QUESTION',
  'EXAM_WINDOW',
  'MEDIA'
];

function formatDateTime(iso?: string | null): string {
  if (!iso) return '—';
  try {
    return new Date(iso).toLocaleString('vi-VN', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit'
    });
  } catch {
    return iso;
  }
}

export const AuditLogsPage: React.FC = () => {
  const [logs, setLogs] = useState<AuditLogItem[]>([]);
  const [actionFilter, setActionFilter] = useState<string>('ALL');
  const [entityFilter, setEntityFilter] = useState<string>('ALL');
  const [page, setPage] = useState<number>(0);
  const [totalPages, setTotalPages] = useState<number>(1);
  const [totalElements, setTotalElements] = useState<number>(0);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);
  const [selectedLog, setSelectedLog] = useState<AuditLogItem | null>(null);

  const loadLogs = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetchAdminAuditLogs({
        action: actionFilter,
        entityType: entityFilter,
        page,
        size: 25
      });
      setLogs(res.content);
      setTotalPages(Math.max(1, res.totalPages));
      setTotalElements(res.totalElements);
    } catch (err: unknown) {
      setLogs([]);
      setError(err instanceof Error ? err.message : 'Không thể tải nhật ký kiểm toán.');
    } finally {
      setLoading(false);
    }
  }, [actionFilter, entityFilter, page]);

  useEffect(() => {
    let cancelled = false;
    Promise.resolve()
      .then(() => {
        if (!cancelled) {
          setLoading(true);
          setError(null);
        }
        return fetchAdminAuditLogs({
          action: actionFilter,
          entityType: entityFilter,
          page,
          size: 25
        });
      })
      .then((res) => {
        if (cancelled) return;
        setLogs(res.content);
        setTotalPages(Math.max(1, res.totalPages));
        setTotalElements(res.totalElements);
        setError(null);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setLogs([]);
        setError(err instanceof Error ? err.message : 'Không thể tải nhật ký kiểm toán.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [actionFilter, entityFilter, page]);

  useEffect(() => {
    if (!selectedLog) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setSelectedLog(null);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [selectedLog]);

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-2xl font-black text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[28px]">policy</span>
            <span>Nhật ký Kiểm toán Hệ thống (Audit Logs)</span>
          </h1>
          <p className="text-xs text-on-surface-variant mt-1">
            Truy vết thao tác quản trị quan trọng về người dùng, đề thi, thanh toán và phân quyền (Quản trị cấp cao)
          </p>
        </div>

        <button
          type="button"
          onClick={() => void loadLogs()}
          disabled={loading}
          className="h-9 px-3.5 rounded-xl bg-surface-container hover:bg-surface-container-high text-on-surface text-xs font-bold flex items-center gap-1.5 self-start sm:self-auto"
        >
          <span className={`material-symbols-outlined text-[16px] ${loading ? 'animate-spin' : ''}`}>refresh</span>
          <span>Làm mới</span>
        </button>
      </div>

      {/* Filters */}
      <div className="p-4 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3 flex-wrap">
          <div className="flex items-center gap-2">
            <span className="text-xs font-bold text-outline">Hành động:</span>
            <select
              aria-label="Lọc theo hành động"
              value={actionFilter}
              onChange={(e) => {
                setActionFilter(e.target.value);
                setPage(0);
              }}
              className="h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low text-xs"
            >
              {ACTION_OPTIONS.map((a) => (
                <option key={a} value={a}>
                  {a === 'ALL' ? 'Tất cả hành động' : a}
                </option>
              ))}
            </select>
          </div>

          <div className="flex items-center gap-2">
            <span className="text-xs font-bold text-outline">Đối tượng:</span>
            <select
              aria-label="Lọc theo đối tượng"
              value={entityFilter}
              onChange={(e) => {
                setEntityFilter(e.target.value);
                setPage(0);
              }}
              className="h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low text-xs"
            >
              {ENTITY_OPTIONS.map((en) => (
                <option key={en} value={en}>
                  {en === 'ALL' ? 'Tất cả đối tượng' : en}
                </option>
              ))}
            </select>
          </div>
        </div>

        <span className="text-xs text-outline">
          Tổng: <strong className="text-on-surface">{totalElements}</strong> bản ghi
        </span>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-xs font-semibold flex items-center justify-between gap-3">
          <span>{error}</span>
          <button
            type="button"
            onClick={() => void loadLogs()}
            className="px-3 py-1 rounded-lg bg-rose-600 text-white font-bold"
          >
            Thử lại
          </button>
        </div>
      )}

      {/* Logs Table */}
      <div className="rounded-2xl bg-surface-container-lowest border border-outline-variant/30 overflow-hidden shadow-sm">
        {loading ? (
          <div className="p-12 text-center text-outline text-sm">Đang tải nhật ký kiểm toán...</div>
        ) : logs.length === 0 ? (
          <div className="p-12 text-center text-outline text-sm">
            Không có bản ghi kiểm toán nào phù hợp với bộ lọc.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs border-collapse">
              <thead>
                <tr className="border-b border-outline-variant/20 bg-surface-container-low text-[11px] font-bold text-outline uppercase">
                  <th className="p-3.5">Thời gian</th>
                  <th className="p-3.5">Người thực hiện</th>
                  <th className="p-3.5">Hành động</th>
                  <th className="p-3.5">Đối tượng</th>
                  <th className="p-3.5">Mô tả</th>
                  <th className="p-3.5">IP</th>
                  <th className="p-3.5 text-right">Chi tiết</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-outline-variant/15">
                {logs.map((log) => (
                  <tr key={log.id} className="hover:bg-surface-container-low/40">
                    <td className="p-3.5 font-mono text-[11px] text-outline whitespace-nowrap">
                      {formatDateTime(log.createdAt)}
                    </td>
                    <td className="p-3.5 whitespace-nowrap">
                      <div className="font-semibold text-on-surface">
                        {log.userFullName || (log.userId ? `User #${log.userId}` : 'Hệ thống')}
                      </div>
                      {log.userEmail && (
                        <div className="text-[11px] text-outline">{log.userEmail}</div>
                      )}
                    </td>
                    <td className="p-3.5 whitespace-nowrap">
                      <span className="px-2 py-0.5 rounded bg-primary/10 text-primary font-mono font-bold text-[11px]">
                        {log.action}
                      </span>
                    </td>
                    <td className="p-3.5 whitespace-nowrap font-mono text-on-surface">
                      {log.entityType}
                      {log.entityId ? ` #${log.entityId}` : ''}
                    </td>
                    <td className="p-3.5 max-w-xs truncate text-on-surface-variant">
                      {log.description || '—'}
                    </td>
                    <td className="p-3.5 font-mono text-[11px] text-outline whitespace-nowrap">
                      {log.ipAddress || '—'}
                    </td>
                    <td className="p-3.5 text-right whitespace-nowrap">
                      <button
                        type="button"
                        onClick={() => setSelectedLog(log)}
                        className="px-2.5 py-1 rounded-lg bg-surface-container hover:bg-surface-container-high text-primary font-bold text-[11px]"
                      >
                        Xem JSON
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {totalPages > 1 && (
          <div className="p-4 border-t border-outline-variant/20 flex items-center justify-between text-xs">
            <span className="text-outline">Trang {page + 1} / {totalPages}</span>
            <div className="flex gap-2">
              <button
                type="button"
                disabled={page === 0 || loading}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="px-3 py-1.5 rounded-lg bg-surface-container-high disabled:opacity-40 font-bold"
              >
                Trang trước
              </button>
              <button
                type="button"
                disabled={page + 1 >= totalPages || loading}
                onClick={() => setPage((p) => p + 1)}
                className="px-3 py-1.5 rounded-lg bg-surface-container-high disabled:opacity-40 font-bold"
              >
                Trang sau
              </button>
            </div>
          </div>
        )}
      </div>

      {/* JSON Payload Detail Modal */}
      {selectedLog && (
        <div
          className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4"
          onClick={(e) => {
            if (e.target === e.currentTarget) setSelectedLog(null);
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="audit-log-modal-title"
            className="bg-surface-container-lowest w-full max-w-2xl rounded-2xl border border-outline-variant/40 shadow-2xl overflow-hidden max-h-[85vh] flex flex-col"
          >
            <div className="p-4 border-b border-outline-variant/20 flex items-center justify-between bg-surface-container-low/50">
              <h3 id="audit-log-modal-title" className="font-bold text-sm text-on-surface">
                Audit Log #{selectedLog.id} · {selectedLog.action} ({selectedLog.entityType})
              </h3>
              <button
                type="button"
                onClick={() => setSelectedLog(null)}
                aria-label="Đóng chi tiết nhật ký"
                className="text-outline hover:text-on-surface"
              >
                <span className="material-symbols-outlined">close</span>
              </button>
            </div>
            <div className="p-5 overflow-y-auto space-y-3 text-xs">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 p-3 rounded-xl bg-surface-container-low">
                <div><span className="text-outline">Thời gian:</span> <strong>{formatDateTime(selectedLog.createdAt)}</strong></div>
                <div><span className="text-outline">IP:</span> <strong className="font-mono">{selectedLog.ipAddress || '—'}</strong></div>
                <div className="sm:col-span-2"><span className="text-outline">Mô tả:</span> <strong>{selectedLog.description || '—'}</strong></div>
              </div>
              {selectedLog.oldValue !== null && selectedLog.oldValue !== undefined && (
                <div className="space-y-1">
                  <div className="font-bold text-outline uppercase text-[11px]">Giá trị cũ (oldValue)</div>
                  <pre className="p-3 rounded-xl bg-slate-900 text-slate-100 text-[11px] overflow-x-auto">
                    {JSON.stringify(selectedLog.oldValue, null, 2)}
                  </pre>
                </div>
              )}
              {selectedLog.newValue !== null && selectedLog.newValue !== undefined && (
                <div className="space-y-1">
                  <div className="font-bold text-outline uppercase text-[11px]">Giá trị mới (newValue)</div>
                  <pre className="p-3 rounded-xl bg-slate-900 text-slate-100 text-[11px] overflow-x-auto">
                    {JSON.stringify(selectedLog.newValue, null, 2)}
                  </pre>
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
