import React from 'react';
import { formatSessionStatusVi, type AdminSessionSummary } from '../../types/exam';
import { formatDateTime } from '../../utils/formatters';
import { PaginationBar } from '../../components/common/PaginationBar';

export interface ExamSessionsTableProps {
  sessions: AdminSessionSummary[];
  loading: boolean;
  page: number;
  totalPages: number;
  totalElements: number;
  onPageChange: (nextPage: number) => void;
  onOpenDetail: (sessionId: number) => void;
}

export const ExamSessionsTable: React.FC<ExamSessionsTableProps> = ({
  sessions,
  loading,
  page,
  totalPages,
  totalElements,
  onPageChange,
  onOpenDetail
}) => {
  return (
    <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant/30 overflow-hidden shadow-sm">
      {loading ? (
        <div className="p-12 text-center text-outline flex items-center justify-center gap-2 text-sm">
          <span className="w-4 h-4 border-2 border-primary border-t-transparent rounded-full animate-spin" />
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
              {sessions.map((s) => {
                const vCount = s.violationCount ?? 0;
                const vClass =
                  vCount === 0
                    ? 'bg-emerald-100 text-emerald-800'
                    : vCount < 3
                      ? 'bg-amber-100 text-amber-800'
                      : 'bg-rose-100 text-rose-800';
                return (
                  <tr key={s.id} className="hover:bg-surface-container-low/40 transition-colors">
                    <td className="p-3.5 font-mono font-bold text-primary">#{s.id}</td>
                    <td className="p-3.5">
                      <div className="font-semibold text-on-surface">
                        {s.studentName || `User #${s.userId}`}
                      </div>
                      <div className="text-[11px] text-outline">{s.studentEmail || '—'}</div>
                    </td>
                    <td className="p-3.5">
                      <div className="font-medium text-on-surface">
                        {s.examTitle || s.examCode || `Exam #${s.examId}`}
                      </div>
                      {s.windowCode && (
                        <div className="text-[11px] font-mono text-outline">
                          Ca: {s.windowCode}
                        </div>
                      )}
                    </td>
                    <td className="p-3.5 font-mono font-semibold text-primary">
                      {s.variantCode || '—'}
                    </td>
                    <td className="p-3.5">
                      <span
                        className={`px-2 py-0.5 rounded-full text-[11px] font-bold ${
                          s.status === 'SUBMITTED'
                            ? 'bg-emerald-100 text-emerald-800'
                            : 'bg-sky-100 text-sky-800'
                        }`}
                      >
                        {formatSessionStatusVi(s.status)}
                      </span>
                    </td>
                    <td className="p-3.5">
                      {s.rawScore !== null && s.rawScore !== undefined ? (
                        <div>
                          <span className="font-bold text-on-surface">
                            {Number(s.rawScore).toFixed(1)}/{Number(s.maxRawScore ?? 150).toFixed(0)}
                          </span>
                          <span className="text-outline ml-1">
                            ({Number(s.scorePercentage ?? 0).toFixed(1)}%)
                          </span>
                        </div>
                      ) : (
                        <span className="text-outline">—</span>
                      )}
                    </td>
                    <td className="p-3.5 space-y-1">
                      <span
                        className={`inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-bold ${vClass}`}
                      >
                        {vCount} vi phạm
                      </span>
                      {s.autoSubmittedByProctoring && (
                        <div className="text-[10px] font-bold text-rose-700">Thu bài tự động</div>
                      )}
                    </td>
                    <td className="p-3.5 text-[11px] text-outline">
                      {formatDateTime(s.submittedAt || s.startedAt, { includeSeconds: true })}
                    </td>
                    <td className="p-3.5 text-right">
                      <button
                        type="button"
                        onClick={() => onOpenDetail(s.id)}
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

      <PaginationBar
        page={page}
        totalPages={Math.max(1, totalPages)}
        totalElements={totalElements}
        itemLabel="phiên"
        disabled={loading}
        onPageChange={onPageChange}
      />
    </div>
  );
};
