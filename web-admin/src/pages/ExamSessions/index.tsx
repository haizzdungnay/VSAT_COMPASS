import React, { useEffect, useState } from 'react';
import type {
  AdminSessionDetail,
  ExamItem,
  ExamScheduleItem
} from '../../types/exam';
import {
  exportAdminSessions,
  fetchAdminSessionDetail,
  fetchAdminSessions,
  fetchExams,
  fetchSchedules,
  type AdminSessionPageResult
} from '../../services/api';
import { useDebouncedValue } from '../../hooks/useDebouncedValue';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { getErrorMessage } from '../../utils/formatters';
import { ExamSessionsFilterBar } from './ExamSessionsFilterBar';
import { ExamSessionsTable } from './ExamSessionsTable';
import { SessionProctoringDetailModal } from './SessionProctoringDetailModal';

interface ExamSessionsPageProps {
  initialWindowId?: number | null;
}

const EMPTY_SESSION_PAGE: AdminSessionPageResult = {
  content: [],
  totalElements: 0,
  totalPages: 0,
  number: 0,
  size: 20
};

export const ExamSessionsPage: React.FC<ExamSessionsPageProps> = ({ initialWindowId }) => {
  const [page, setPage] = useState<number>(0);
  const [windows, setWindows] = useState<ExamScheduleItem[]>([]);
  const [exams, setExams] = useState<ExamItem[]>([]);

  const [selectedWindowId, setSelectedWindowId] = useState<string>(
    initialWindowId ? String(initialWindowId) : ''
  );
  const [selectedExamId, setSelectedExamId] = useState<string>('');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [onlyViolations, setOnlyViolations] = useState<boolean>(false);
  const [searchQuery, setSearchQuery] = useState<string>('');
  const debouncedSearchQuery = useDebouncedValue(searchQuery, 300);

  const [exportError, setExportError] = useState<string | null>(null);
  const [exporting, setExporting] = useState<'xlsx' | 'csv' | null>(null);

  const [detailModal, setDetailModal] = useState<{
    open: boolean;
    loading: boolean;
    detail: AdminSessionDetail | null;
    error: string | null;
  }>({ open: false, loading: false, detail: null, error: null });

  useEffect(() => {
    let active = true;
    fetchSchedules()
      .then((list) => {
        if (active) setWindows(list);
      })
      .catch(() => {
        if (active) setWindows([]);
      });
    fetchExams()
      .then((list) => {
        if (active) setExams(list);
      })
      .catch(() => {
        if (active) setExams([]);
      });
    return () => {
      active = false;
    };
  }, []);

  const {
    data: sessionPage,
    loading,
    error: fetchError,
    reload: loadSessions
  } = useAsyncResource<AdminSessionPageResult>(
    () =>
      fetchAdminSessions({
        examWindowId: selectedWindowId ? Number(selectedWindowId) : undefined,
        examId: selectedExamId ? Number(selectedExamId) : undefined,
        status: statusFilter,
        minViolations: onlyViolations ? 1 : undefined,
        q: debouncedSearchQuery,
        page,
        size: 20
      }),
    [selectedWindowId, selectedExamId, statusFilter, onlyViolations, debouncedSearchQuery, page],
    {
      initialData: EMPTY_SESSION_PAGE,
      resetOnError: true,
      fallbackError: 'Không thể tải danh sách phiên thi'
    }
  );

  const errorMessage = exportError || fetchError;
  const sessions = sessionPage.content;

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
        error: getErrorMessage(err, 'Không thể tải chi tiết phiên thi')
      });
    }
  };

  const handleExport = async (format: 'xlsx' | 'csv') => {
    setExporting(format);
    setExportError(null);
    try {
      await exportAdminSessions({
        format,
        examWindowId: selectedWindowId ? Number(selectedWindowId) : undefined,
        examId: selectedExamId ? Number(selectedExamId) : undefined,
        status: statusFilter
      });
    } catch (err: unknown) {
      setExportError(getErrorMessage(err, 'Xuất bảng điểm thất bại'));
    } finally {
      setExporting(null);
    }
  };

  const inProgressCount = sessions.filter((s) => s.status === 'IN_PROGRESS').length;
  const submittedCount = sessions.filter((s) => s.status === 'SUBMITTED').length;
  const flaggedCount = sessions.filter((s) => s.violationCount > 0).length;
  const autoSubmittedCount = sessions.filter((s) => Boolean(s.autoSubmittedByProctoring)).length;

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      <div className="flex flex-col lg:flex-row justify-between items-start lg:items-center gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[30px]">monitoring</span>
            Giám sát Phiên thi & Xuất Bảng điểm
          </h1>
          <p className="text-body-md text-outline mt-1">
            Theo dõi thí sinh theo ca thi, kiểm tra nhật ký chống gian lận (proctoring) và xuất bảng
            điểm Excel/CSV.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => void handleExport('xlsx')}
            disabled={exporting !== null}
            className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold flex items-center gap-1.5 shadow-sm disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">table_view</span>
            <span>{exporting === 'xlsx' ? 'Đang xuất...' : 'Xuất Excel (.xlsx)'}</span>
          </button>
          <button
            type="button"
            onClick={() => void handleExport('csv')}
            disabled={exporting !== null}
            className="px-4 py-2 rounded-xl bg-surface-container-high hover:bg-surface-container-highest text-on-surface text-xs font-bold flex items-center gap-1.5 disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">download</span>
            <span>{exporting === 'csv' ? 'Đang xuất...' : 'Xuất CSV (.csv)'}</span>
          </button>
        </div>
      </div>

      {errorMessage && (
        <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800 text-sm flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-red-600">error</span>
            <span>{errorMessage}</span>
          </div>
          <button
            type="button"
            onClick={() => {
              setExportError(null);
              void loadSessions();
            }}
            className="px-3 py-1 rounded-lg bg-red-600 text-white text-xs font-bold hover:bg-red-700"
          >
            Thử lại
          </button>
        </div>
      )}

      <div className="grid grid-cols-2 md:grid-cols-5 gap-3">
        <div className="bg-surface-container-lowest p-4 rounded-2xl border border-outline-variant/30 shadow-sm">
          <span className="font-label-sm uppercase text-outline">Tổng phiên (lọc)</span>
          <div className="font-headline-lg font-bold text-on-surface mt-1">
            {sessionPage.totalElements}
          </div>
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

      <ExamSessionsFilterBar
        windows={windows}
        exams={exams}
        selectedWindowId={selectedWindowId}
        selectedExamId={selectedExamId}
        statusFilter={statusFilter}
        searchQuery={searchQuery}
        onlyViolations={onlyViolations}
        onWindowChange={(value) => {
          setSelectedWindowId(value);
          setPage(0);
        }}
        onExamChange={(value) => {
          setSelectedExamId(value);
          setPage(0);
        }}
        onStatusChange={(value) => {
          setStatusFilter(value);
          setPage(0);
        }}
        onSearchChange={(value) => {
          setSearchQuery(value);
          setPage(0);
        }}
        onOnlyViolationsChange={(checked) => {
          setOnlyViolations(checked);
          setPage(0);
        }}
      />

      <ExamSessionsTable
        sessions={sessions}
        loading={loading}
        page={page}
        totalPages={sessionPage.totalPages}
        totalElements={sessionPage.totalElements}
        onPageChange={setPage}
        onOpenDetail={(id) => void handleOpenDetail(id)}
      />

      <SessionProctoringDetailModal
        isOpen={detailModal.open}
        loading={detailModal.loading}
        detail={detailModal.detail}
        error={detailModal.error}
        onClose={() => setDetailModal({ open: false, loading: false, detail: null, error: null })}
      />
    </div>
  );
};
