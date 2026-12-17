import React, { useCallback, useEffect, useState } from 'react';
import type {
  AdminSessionDetail,
  AdminSessionSummary,
  ExamItem,
  ExamScheduleItem
} from '../../types/exam';
import { formatSessionStatusVi } from '../../types/exam';
import {
  exportAdminSessions,
  fetchAdminSessionDetail,
  fetchAdminSessions,
  fetchExams,
  fetchSchedules
} from '../../services/api';

interface ExamSessionsPageProps {
  initialWindowId?: number | null;
}

export const ExamSessionsPage: React.FC<ExamSessionsPageProps> = ({ initialWindowId }) => {
  const [sessions, setSessions] = useState<AdminSessionSummary[]>([]);
  const [totalElements, setTotalElements] = useState<number>(0);
  const [totalPages, setTotalPages] = useState<number>(0);
  const [page, setPage] = useState<number>(0);

  const [windows, setWindows] = useState<ExamScheduleItem[]>([]);
  const [exams, setExams] = useState<ExamItem[]>([]);

  const [selectedWindowId, setSelectedWindowId] = useState<string>(initialWindowId ? String(initialWindowId) : '');
  const [selectedExamId, setSelectedExamId] = useState<string>('');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [onlyViolations, setOnlyViolations] = useState<boolean>(false);
  const [searchQuery, setSearchQuery] = useState<string>('');
  const [debouncedSearchQuery, setDebouncedSearchQuery] = useState<string>('');

  useEffect(() => {
    const t = window.setTimeout(() => setDebouncedSearchQuery(searchQuery), 300);
    return () => window.clearTimeout(t);
  }, [searchQuery]);

  const [loading, setLoading] = useState<boolean>(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [exporting, setExporting] = useState<'xlsx' | 'csv' | null>(null);

  const [detailModal, setDetailModal] = useState<{
    open: boolean;
    loading: boolean;
    detail: AdminSessionDetail | null;
    error: string | null;
  }>({ open: false, loading: false, detail: null, error: null });

  useEffect(() => {
    fetchSchedules().then(setWindows).catch(() => {});
    fetchExams().then(setExams).catch(() => {});
  }, []);

  const loadSessions = useCallback(async () => {
    setLoading(true);
    setErrorMessage(null);
    try {
      const res = await fetchAdminSessions({
        examWindowId: selectedWindowId ? Number(selectedWindowId) : undefined,
        examId: selectedExamId ? Number(selectedExamId) : undefined,
        status: statusFilter,
        minViolations: onlyViolations ? 1 : undefined,
        q: debouncedSearchQuery,
        page,
        size: 20
      });
      setSessions(res.content);
      setTotalElements(res.totalElements);
      setTotalPages(res.totalPages);
    } catch (err: unknown) {
      setSessions([]);
      setTotalElements(0);
      setTotalPages(0);
      setErrorMessage(err instanceof Error ? err.message : 'Không thể tải danh sách phiên thi');
    } finally {
      setLoading(false);
    }
  }, [selectedWindowId, selectedExamId, statusFilter, onlyViolations, debouncedSearchQuery, page]);

  useEffect(() => {
    let cancelled = false;
    Promise.resolve()
      .then(() => {
        if (!cancelled) {
          setLoading(true);
          setErrorMessage(null);
        }
        return fetchAdminSessions({
          examWindowId: selectedWindowId ? Number(selectedWindowId) : undefined,
          examId: selectedExamId ? Number(selectedExamId) : undefined,
          status: statusFilter,
          minViolations: onlyViolations ? 1 : undefined,
          q: debouncedSearchQuery,
          page,
          size: 20
        });
      })
      .then(res => {
        if (cancelled) return;
        setSessions(res.content);
        setTotalElements(res.totalElements);
        setTotalPages(res.totalPages);
        setErrorMessage(null);
        setLoading(false);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setSessions([]);
        setTotalElements(0);
        setTotalPages(0);
        setErrorMessage(err instanceof Error ? err.message : 'Không thể tải danh sách phiên thi');
        setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [selectedWindowId, selectedExamId, statusFilter, onlyViolations, debouncedSearchQuery, page]);

  useEffect(() => {
    if (!detailModal.open) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setDetailModal({ open: false, loading: false, detail: null, error: null });
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [detailModal.open]);

  const handleOpenDetail = async (sessionId: number) => {
    setDetailModal({ open: true, loading: true, detail: null, error: null });
    try {
      const detail = await fetchAdminSessionDetail(sessionId);
      setDetailModal({ open: true, loading: false, detail, error: null });
    } catch (err: unknown) {
      setDetailModal({
        open: true,
        loading: false,
        detail: null,
        error: err instanceof Error ? err.message : 'Không thể tải chi tiết phiên thi'
      });
    }
  };

  const handleExport = async (format: 'xlsx' | 'csv') => {
    setExporting(format);
    setErrorMessage(null);
    try {
      await exportAdminSessions({
        format,
        examWindowId: selectedWindowId ? Number(selectedWindowId) : undefined,
        examId: selectedExamId ? Number(selectedExamId) : undefined,
        status: statusFilter
      });
    } catch (err: unknown) {
      setErrorMessage(err instanceof Error ? err.message : 'Xuất bảng điểm thất bại');
    } finally {
      setExporting(null);
    }
  };

  const formatDateTime = (iso?: string | null) => {
    if (!iso) return '—';
    try {
      return new Date(iso).toLocaleString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
        day: '2-digit',
        month: '2-digit',
        year: 'numeric'
      });
    } catch {
      return iso;
    }
  };

  const inProgressCount = sessions.filter(s => s.status === 'IN_PROGRESS').length;
  const submittedCount = sessions.filter(s => s.status === 'SUBMITTED').length;
  const flaggedCount = sessions.filter(s => s.violationCount > 0).length;
  const autoSubmittedCount = sessions.filter(s => Boolean(s.autoSubmittedByProctoring)).length;

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      {/* Header */}
      <div className="flex flex-col lg:flex-row justify-between items-start lg:items-center gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[30px]">monitoring</span>
            Giám sát Phiên thi & Xuất Bảng điểm
          </h1>
          <p className="text-body-md text-outline mt-1">
            Theo dõi thí sinh theo ca thi, kiểm tra nhật ký chống gian lận (proctoring) và xuất bảng điểm Excel/CSV.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => handleExport('xlsx')}
            disabled={exporting !== null}
            className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold flex items-center gap-1.5 shadow-sm disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">table_view</span>
            <span>{exporting === 'xlsx' ? 'Đang xuất...' : 'Xuất Excel (.xlsx)'}</span>
          </button>
          <button
            type="button"
            onClick={() => handleExport('csv')}
            disabled={exporting !== null}
            className="px-4 py-2 rounded-xl bg-surface-container-high hover:bg-surface-container-highest text-on-surface text-xs font-bold flex items-center gap-1.5 disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">download</span>
            <span>{exporting === 'csv' ? 'Đang xuất...' : 'Xuất CSV (.csv)'}</span>
          </button>
        </div>
      </div>

      {/* Error banner */}
      {errorMessage && (
        <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800 text-sm flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-red-600">error</span>
            <span>{errorMessage}</span>
          </div>
          <button
            type="button"
            onClick={loadSessions}
            className="px-3 py-1 rounded-lg bg-red-600 text-white text-xs font-bold hover:bg-red-700"
          >
            Thử lại
          </button>
        </div>
      )}

      {/* KPI cards */}
      <div className="grid grid-cols-2 md:grid-cols-5 gap-3">
        <div className="bg-surface-container-lowest p-4 rounded-2xl border border-outline-variant/30 shadow-sm">
          <span className="font-label-sm uppercase text-outline">Tổng phiên (lọc)</span>
          <div className="font-headline-lg font-bold text-on-surface mt-1">{totalElements}</div>
        </div>
        <div className="bg-surface-container-lowest p-4 rounded-2xl border border-outline-variant/30 shadow-sm">
          <span className="font-label-sm uppercase text-outline">Đang thi (trang)</span>
          <div className="font-headline-lg font-bold text-sky-700 mt-1">{inProgressCount}</div>
        </div>
        <div className="bg-surface-container-lowest p-4 rounded-2xl border border-outline-variant/30 shadow-sm">
          <span className="font-label-sm uppercase text-outline">Đã nộp (trang)</span>
          <div className="font-headline-lg font-bold text-emerald-700 mt-1">{submittedCount}</div>
        </div>
        <div className="bg-surface-container-lowest p-4 rounded-2xl border border-amber-200 bg-amber-50/40 shadow-sm">
          <span className="font-label-sm uppercase text-amber-800">Có vi phạm</span>
          <div className="font-headline-lg font-bold text-amber-700 mt-1">{flaggedCount}</div>
        </div>
        <div className="bg-surface-container-lowest p-4 rounded-2xl border border-rose-200 bg-rose-50/40 shadow-sm">
          <span className="font-label-sm uppercase text-rose-800">Thu bài tự động</span>
          <div className="font-headline-lg font-bold text-rose-700 mt-1">{autoSubmittedCount}</div>
        </div>
      </div>

      {/* Filters */}
      <div className="bg-surface-container-lowest p-4 rounded-2xl border border-outline-variant/30 shadow-sm grid grid-cols-1 md:grid-cols-5 gap-3 items-center">
        <select
          value={selectedWindowId}
          onChange={(e) => { setSelectedWindowId(e.target.value); setPage(0); }}
          className="p-2.5 rounded-xl bg-surface-container-low border border-outline-variant/40 text-xs text-on-surface"
        >
          <option value="">Tất cả ca thi</option>
          {windows.map(w => (
            <option key={w.id} value={w.id}>
              {w.name || w.windowCode} ({w.windowCode})
            </option>
          ))}
        </select>

        <select
          value={selectedExamId}
          onChange={(e) => { setSelectedExamId(e.target.value); setPage(0); }}
          className="p-2.5 rounded-xl bg-surface-container-low border border-outline-variant/40 text-xs text-on-surface"
        >
          <option value="">Tất cả bài kiểm tra</option>
          {exams.map(ex => (
            <option key={ex.id} value={ex.id}>
              {ex.title} ({ex.examCode})
            </option>
          ))}
        </select>

        <select
          value={statusFilter}
          onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}
          className="p-2.5 rounded-xl bg-surface-container-low border border-outline-variant/40 text-xs text-on-surface"
        >
          <option value="ALL">Mọi trạng thái</option>
          <option value="IN_PROGRESS">Đang làm bài</option>
          <option value="SUBMITTED">Đã nộp bài</option>
        </select>

        <input
          type="text"
          value={searchQuery}
          onChange={(e) => { setSearchQuery(e.target.value); setPage(0); }}
          placeholder="Tìm tên, email thí sinh..."
          className="p-2.5 rounded-xl bg-surface-container-low border border-outline-variant/40 text-xs text-on-surface"
        />

        <label className="flex items-center gap-2 text-xs font-semibold text-on-surface cursor-pointer select-none px-2">
          <input
            type="checkbox"
            checked={onlyViolations}
            onChange={(e) => { setOnlyViolations(e.target.checked); setPage(0); }}
            className="w-4 h-4 rounded text-primary"
          />
          <span>Chỉ phiên có vi phạm</span>
        </label>
      </div>

      {/* Sessions Table */}
      <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant/30 overflow-hidden shadow-sm">
        {loading ? (
          <div className="p-12 text-center text-outline flex items-center justify-center gap-2 text-sm">
            <span className="w-4 h-4 border-2 border-primary border-t-transparent rounded-full animate-spin"></span>
            Đang tải danh sách phiên thi...
          </div>
        ) : sessions.length === 0 ? (
          <div className="p-12 text-center text-outline text-sm">
            Không có phiên thi nào phù hợp với bộ lọc.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs border-collapse">
              <thead>
                <tr className="border-b border-outline-variant/20 bg-surface-container-low font-label-md text-on-surface-variant">
                  <th className="p-3.5">Phiên</th>
                  <th className="p-3.5">Thí sinh</th>
                  <th className="p-3.5">Bài / Ca thi</th>
                  <th className="p-3.5">Mã đề</th>
                  <th className="p-3.5">Trạng thái</th>
                  <th className="p-3.5">Điểm số</th>
                  <th className="p-3.5">Vi phạm</th>
                  <th className="p-3.5">Thời gian nộp</th>
                  <th className="p-3.5 text-right">Chi tiết</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-outline-variant/10">
                {sessions.map(s => {
                  const vCount = s.violationCount ?? 0;
                  const vClass = vCount === 0
                    ? 'bg-emerald-100 text-emerald-800'
                    : vCount < 3
                    ? 'bg-amber-100 text-amber-800'
                    : 'bg-rose-100 text-rose-800';
                  return (
                    <tr key={s.id} className="hover:bg-surface-container-low/40 transition-colors">
                      <td className="p-3.5 font-mono font-bold text-primary">#{s.id}</td>
                      <td className="p-3.5">
                        <div className="font-semibold text-on-surface">{s.studentName || `User #${s.userId}`}</div>
                        <div className="text-[11px] text-outline">{s.studentEmail || '—'}</div>
                      </td>
                      <td className="p-3.5">
                        <div className="font-medium text-on-surface">{s.examTitle || s.examCode || `Exam #${s.examId}`}</div>
                        {s.windowCode && (
                          <div className="text-[11px] font-mono text-outline">Ca: {s.windowCode}</div>
                        )}
                      </td>
                      <td className="p-3.5 font-mono font-semibold text-primary">
                        {s.variantCode || '—'}
                      </td>
                      <td className="p-3.5">
                        <span className={`px-2 py-0.5 rounded-full text-[11px] font-bold ${
                          s.status === 'SUBMITTED'
                            ? 'bg-emerald-100 text-emerald-800'
                            : 'bg-sky-100 text-sky-800'
                        }`}>
                          {formatSessionStatusVi(s.status)}
                        </span>
                      </td>
                      <td className="p-3.5">
                        {s.rawScore !== null && s.rawScore !== undefined ? (
                          <div>
                            <span className="font-bold text-on-surface">
                              {Number(s.rawScore).toFixed(1)}/{Number(s.maxRawScore ?? 150).toFixed(0)}
                            </span>
                            <span className="text-outline ml-1">({Number(s.scorePercentage ?? 0).toFixed(1)}%)</span>
                          </div>
                        ) : (
                          <span className="text-outline">—</span>
                        )}
                      </td>
                      <td className="p-3.5 space-y-1">
                        <span className={`inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-bold ${vClass}`}>
                          {vCount} vi phạm
                        </span>
                        {s.autoSubmittedByProctoring && (
                          <div className="text-[10px] font-bold text-rose-700">Thu bài tự động</div>
                        )}
                      </td>
                      <td className="p-3.5 text-[11px] text-outline">
                        {formatDateTime(s.submittedAt || s.startedAt)}
                      </td>
                      <td className="p-3.5 text-right">
                        <button
                          type="button"
                          onClick={() => handleOpenDetail(s.id)}
                          className="px-3 py-1.5 rounded-lg bg-primary/10 hover:bg-primary/20 text-primary font-bold text-[11px] transition-colors"
                        >
                          Chi tiết & Log
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}

        {totalPages > 1 && (
          <div className="p-4 border-t border-outline-variant/20 flex items-center justify-between text-xs">
            <span className="text-outline">
              Trang {page + 1} / {totalPages} ({totalElements} phiên)
            </span>
            <div className="flex gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => setPage(p => Math.max(0, p - 1))}
                className="px-3 py-1 rounded-lg bg-surface-container-high disabled:opacity-40 font-semibold"
              >
                Trước
              </button>
              <button
                type="button"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage(p => p + 1)}
                className="px-3 py-1 rounded-lg bg-surface-container-high disabled:opacity-40 font-semibold"
              >
                Sau
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Proctoring Detail Modal */}
      {detailModal.open && (
        <div
          className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4"
          onClick={(e) => {
            if (e.target === e.currentTarget) {
              setDetailModal({ open: false, loading: false, detail: null, error: null });
            }
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="session-proctoring-modal-title"
            className="bg-surface-container-lowest w-full max-w-2xl rounded-2xl border border-outline-variant/30 shadow-xl overflow-hidden max-h-[85vh] flex flex-col"
          >
            <div className="p-5 border-b border-outline-variant/20 flex items-center justify-between bg-surface-container-low/50">
              <h2 id="session-proctoring-modal-title" className="font-headline-sm text-on-surface flex items-center gap-2">
                <span className="material-symbols-outlined text-primary">security</span>
                Chi tiết Phiên thi & Nhật ký Giám sát
              </h2>
              <button
                type="button"
                onClick={() => setDetailModal({ open: false, loading: false, detail: null, error: null })}
                aria-label="Đóng chi tiết phiên thi"
                className="text-outline hover:text-on-surface"
              >
                <span className="material-symbols-outlined">close</span>
              </button>
            </div>

            <div className="p-6 overflow-y-auto space-y-4 text-xs">
              {detailModal.loading ? (
                <div className="py-10 text-center text-outline">Đang tải nhật ký phiên thi...</div>
              ) : detailModal.error ? (
                <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800">{detailModal.error}</div>
              ) : detailModal.detail && (
                <>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 p-4 rounded-xl bg-surface-container-low border border-outline-variant/20">
                    <div><span className="text-outline">Thí sinh:</span> <strong>{detailModal.detail.studentName || `#${detailModal.detail.userId}`}</strong></div>
                    <div><span className="text-outline">Email:</span> <strong>{detailModal.detail.studentEmail || '—'}</strong></div>
                    <div><span className="text-outline">Mã đề:</span> <strong className="font-mono">{detailModal.detail.variantCode || 'Mặc định'}</strong></div>
                    <div><span className="text-outline">Thiết bị / Profile:</span> <strong>{detailModal.detail.deviceType || '—'} / {detailModal.detail.scoringProfileCode || '—'}</strong></div>
                    <div><span className="text-outline">Điểm thô:</span> <strong>{detailModal.detail.rawScore ?? '—'} / {detailModal.detail.maxRawScore ?? 150}</strong></div>
                    <div><span className="text-outline">Vi phạm:</span> <strong className="text-rose-700">{detailModal.detail.violationCount}/3</strong></div>
                  </div>

                  <div className="space-y-2">
                    <h3 className="font-bold text-on-surface text-sm">Nhật ký Vi phạm (Proctoring Logs)</h3>
                    {detailModal.detail.proctoringLogs.length === 0 ? (
                      <div className="p-4 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800">
                        Không ghi nhận vi phạm nào trong phiên thi này.
                      </div>
                    ) : (
                      <div className="space-y-2">
                        {detailModal.detail.proctoringLogs.map((entry, idx) => (
                          <div key={idx} className="p-3 rounded-xl bg-rose-50/60 border border-rose-200 flex items-start justify-between gap-3">
                            <div>
                              <div className="font-mono font-bold text-rose-800">{entry.violationType}</div>
                              {entry.details && <div className="text-on-surface-variant mt-0.5">{entry.details}</div>}
                            </div>
                            <span className="text-[11px] font-mono text-outline whitespace-nowrap">
                              {formatDateTime(entry.timestamp || entry.recordedAt)}
                            </span>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>

                  {Object.keys(detailModal.detail.audioPlayCounts || {}).length > 0 && (
                    <div className="space-y-2">
                      <h3 className="font-bold text-on-surface text-sm">Số lượt nghe Audio</h3>
                      <div className="flex flex-wrap gap-2">
                        {Object.entries(detailModal.detail.audioPlayCounts).map(([k, count]) => (
                          <span key={k} className="px-2.5 py-1 rounded-lg bg-surface-container-high font-mono">
                            {k}: {count} lượt
                          </span>
                        ))}
                      </div>
                    </div>
                  )}
                </>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
