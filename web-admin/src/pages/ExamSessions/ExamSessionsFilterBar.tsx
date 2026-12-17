import React from 'react';
import type { ExamItem, ExamScheduleItem } from '../../types/exam';

export interface ExamSessionsFilterBarProps {
  windows: ExamScheduleItem[];
  exams: ExamItem[];
  selectedWindowId: string;
  selectedExamId: string;
  statusFilter: string;
  searchQuery: string;
  onlyViolations: boolean;
  onWindowChange: (value: string) => void;
  onExamChange: (value: string) => void;
  onStatusChange: (value: string) => void;
  onSearchChange: (value: string) => void;
  onOnlyViolationsChange: (checked: boolean) => void;
}

export const ExamSessionsFilterBar: React.FC<ExamSessionsFilterBarProps> = ({
  windows,
  exams,
  selectedWindowId,
  selectedExamId,
  statusFilter,
  searchQuery,
  onlyViolations,
  onWindowChange,
  onExamChange,
  onStatusChange,
  onSearchChange,
  onOnlyViolationsChange
}) => {
  return (
    <div className="bg-surface-container-lowest p-4 rounded-2xl border border-outline-variant/30 shadow-sm grid grid-cols-1 md:grid-cols-5 gap-3 items-center">
      <select
        value={selectedWindowId}
        onChange={(e) => onWindowChange(e.target.value)}
        className="p-2.5 rounded-xl bg-surface-container-low border border-outline-variant/40 text-xs text-on-surface"
      >
        <option value="">Tất cả ca thi</option>
        {windows.map((w) => (
          <option key={w.id} value={w.id}>
            {w.name || w.windowCode} ({w.windowCode})
          </option>
        ))}
      </select>

      <select
        value={selectedExamId}
        onChange={(e) => onExamChange(e.target.value)}
        className="p-2.5 rounded-xl bg-surface-container-low border border-outline-variant/40 text-xs text-on-surface"
      >
        <option value="">Tất cả bài kiểm tra</option>
        {exams.map((ex) => (
          <option key={ex.id} value={ex.id}>
            {ex.title} ({ex.examCode})
          </option>
        ))}
      </select>

      <select
        value={statusFilter}
        onChange={(e) => onStatusChange(e.target.value)}
        className="p-2.5 rounded-xl bg-surface-container-low border border-outline-variant/40 text-xs text-on-surface"
      >
        <option value="ALL">Mọi trạng thái</option>
        <option value="IN_PROGRESS">Đang làm bài</option>
        <option value="SUBMITTED">Đã nộp bài</option>
      </select>

      <input
        type="text"
        value={searchQuery}
        onChange={(e) => onSearchChange(e.target.value)}
        placeholder="Tìm tên, email thí sinh..."
        className="p-2.5 rounded-xl bg-surface-container-low border border-outline-variant/40 text-xs text-on-surface"
      />

      <label className="flex items-center gap-2 text-xs font-semibold text-on-surface cursor-pointer select-none px-2">
        <input
          type="checkbox"
          checked={onlyViolations}
          onChange={(e) => onOnlyViolationsChange(e.target.checked)}
          className="w-4 h-4 rounded text-primary"
        />
        <span>Chỉ phiên có vi phạm</span>
      </label>
    </div>
  );
};
