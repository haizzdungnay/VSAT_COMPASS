import React from 'react';
import type { ExamScheduleItem } from '../../types/exam';
import { formatDateTime } from '../../utils/formatters';
import { formatResultPolicyVi } from '../../utils/cbt';

export interface SchedulesTableProps {
  schedules: ExamScheduleItem[];
  loading: boolean;
  onStatusChange: (id: number, status: 'UPCOMING' | 'RUNNING' | 'CLOSED') => void;
  onToggleResultsRelease: (id: number, released: boolean) => void;
  onDelete: (id: number) => void;
  onViewSessions?: (windowId: number) => void;
}

const ScheduleStatusBadge: React.FC<{ status: string }> = ({ status }) => {
  switch (status) {
    case 'RUNNING':
      return (
        <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-[12px] font-bold bg-emerald-500/10 text-emerald-700 border border-emerald-500/30">
          <span className="w-2 h-2 rounded-full bg-emerald-600" />
          Đang diễn ra
        </span>
      );
    case 'UPCOMING':
      return (
        <span className="inline-flex items-center gap-1 px-3 py-1 rounded-full text-[12px] font-bold bg-sky-500/10 text-sky-700 border border-sky-500/30">
          <span className="material-symbols-outlined text-[14px]">schedule</span>
          Sắp diễn ra
        </span>
      );
    case 'CLOSED':
      return (
        <span className="inline-flex items-center gap-1 px-3 py-1 rounded-full text-[12px] font-bold bg-surface-container-high text-on-surface-variant border border-outline-variant/30">
          <span className="material-symbols-outlined text-[14px]">lock</span>
          Đã kết thúc
        </span>
      );
    default:
      return null;
  }
};

export const SchedulesTable: React.FC<SchedulesTableProps> = ({
  schedules,
  loading,
  onStatusChange,
  onToggleResultsRelease,
  onDelete,
  onViewSessions
}) => {
  return (
    <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant/30 overflow-hidden shadow-sm">
      <div className="p-4 border-b border-outline-variant/20 bg-surface-container-low/40 flex justify-between items-center">
        <h2 className="font-headline-sm text-on-surface">
          Danh sách Phòng thi & Ca thi ({schedules.length})
        </h2>
        <span className="text-body-sm text-outline">Đồng bộ tự động với máy chủ V-SAT API</span>
      </div>

      {loading ? (
        <div className="p-12 text-center text-outline flex items-center justify-center gap-2">
          <span className="w-4 h-4 border-2 border-primary border-t-transparent rounded-full animate-spin" />
          Đang tải dữ liệu ca thi từ máy chủ...
        </div>
      ) : schedules.length === 0 ? (
        <div className="p-12 text-center text-outline">
          Chưa có ca thi nào phù hợp với bộ lọc.
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-body-sm border-collapse">
            <thead>
              <tr className="border-b border-outline-variant/20 bg-surface-container-low font-label-md text-on-surface-variant">
                <th className="p-3.5 w-32">Trạng thái</th>
                <th className="p-3.5 min-w-[240px]">Tên ca & Đề thi</th>
                <th className="p-3.5 w-36">Chế độ</th>
                <th className="p-3.5 min-w-[220px]">Khung giờ mở ca</th>
                <th className="p-3.5 w-36">Trả điểm</th>
                <th className="p-3.5 w-28 text-center">Thí sinh</th>
                <th className="p-3.5 w-44 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant/10">
              {schedules.map((item) => (
                <tr key={item.id} className="hover:bg-surface-container-low/30 transition-colors">
                  <td className="p-3.5">
                    <ScheduleStatusBadge status={item.status} />
                  </td>
                  <td className="p-3.5 space-y-1">
                    <div className="font-semibold text-on-surface">
                      {item.name || item.windowCode}
                    </div>
                    <div className="text-[12px] text-outline flex items-center gap-2">
                      <span className="font-mono text-primary font-medium">
                        [{item.windowCode}]
                      </span>
                      <span>•</span>
                      <span>{item.examTitle || `Đề #${item.examId}`}</span>
                    </div>
                  </td>
                  <td className="p-3.5">
                    <span className="px-2.5 py-1 rounded-full text-[11px] font-medium bg-surface-container-high text-on-surface">
                      {item.mode === 'PRACTICE' ? 'Luyện tập tự do' : 'Thi thử định kỳ'}
                    </span>
                  </td>
                  <td className="p-3.5 space-y-0.5 text-[12px]">
                    <div className="text-on-surface font-medium">
                      Từ: {formatDateTime(item.startAt)}
                    </div>
                    <div className="text-outline">Đến: {formatDateTime(item.endAt)}</div>
                    {item.gracePeriodMinutes > 0 && (
                      <div className="text-amber-700 font-mono text-[11px]">
                        Trễ tối đa: +{item.gracePeriodMinutes}p
                      </div>
                    )}
                  </td>
                  <td className="p-3.5 text-[12px] space-y-1">
                    <span className="font-medium text-on-surface-variant block">
                      {formatResultPolicyVi(item.resultPolicy)}
                    </span>
                    {item.resultPolicy === 'MANUAL' && (
                      <span
                        className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold ${
                          item.resultsReleased
                            ? 'bg-emerald-100 text-emerald-800'
                            : 'bg-amber-100 text-amber-800'
                        }`}
                      >
                        {item.resultsReleased ? 'Đã công bố' : 'Đang tạm khóa'}
                      </span>
                    )}
                  </td>
                  <td className="p-3.5 text-center">
                    <div className="font-bold text-primary">{item.activeCandidates || 0}</div>
                    <div className="text-[11px] text-outline">
                      {item.totalSubmissions || 0} đã nộp
                    </div>
                  </td>
                  <td className="p-3.5 text-right">
                    <div className="flex items-center justify-end gap-1.5">
                      {item.status === 'UPCOMING' && (
                        <button
                          type="button"
                          onClick={() => onStatusChange(item.id, 'RUNNING')}
                          className="px-2.5 py-1 bg-emerald-600 text-white rounded-lg text-[12px] font-semibold hover:bg-emerald-700 transition"
                          title="Mở ca thi ngay bây giờ"
                        >
                          Mở ca
                        </button>
                      )}
                      {item.status === 'RUNNING' && (
                        <button
                          type="button"
                          onClick={() => onStatusChange(item.id, 'CLOSED')}
                          className="px-2.5 py-1 bg-amber-600 text-white rounded-lg text-[12px] font-semibold hover:bg-amber-700 transition"
                          title="Đóng ca thi ngay"
                        >
                          Đóng ca
                        </button>
                      )}
                      {item.status === 'CLOSED' && (
                        <button
                          type="button"
                          onClick={() => onStatusChange(item.id, 'RUNNING')}
                          className="px-2.5 py-1 bg-surface-container-high text-on-surface rounded-lg text-[12px] font-semibold hover:bg-surface-container-highest transition"
                          title="Mở lại ca thi"
                        >
                          Mở lại
                        </button>
                      )}
                      {item.resultPolicy === 'MANUAL' && (
                        <button
                          type="button"
                          onClick={() => onToggleResultsRelease(item.id, !item.resultsReleased)}
                          className={`px-2.5 py-1 rounded-lg text-[12px] font-semibold transition ${
                            item.resultsReleased
                              ? 'bg-slate-600 text-white hover:bg-slate-700'
                              : 'bg-primary text-white hover:bg-primary/90'
                          }`}
                          title={
                            item.resultsReleased
                              ? 'Tạm ẩn kết quả'
                              : 'Công bố kết quả cho thí sinh'
                          }
                        >
                          {item.resultsReleased ? 'Ẩn kết quả' : 'Công bố kết quả'}
                        </button>
                      )}
                      {onViewSessions && (
                        <button
                          type="button"
                          onClick={() => onViewSessions(item.id)}
                          className="px-2.5 py-1 bg-primary/10 text-primary rounded-lg text-[12px] font-semibold hover:bg-primary/20 transition"
                          title="Xem danh sách bài thi & log giám sát"
                        >
                          Bài thi
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => onDelete(item.id)}
                        className="p-1 text-outline hover:text-error transition rounded-lg hover:bg-error-container/20"
                        title="Xóa ca thi"
                      >
                        <span className="material-symbols-outlined text-[18px]">delete</span>
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};
