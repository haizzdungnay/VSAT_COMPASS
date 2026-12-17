import React from 'react';
import { SUBJECTS } from '../../services/api';

export interface QuestionBankFiltersProps {
  search: string;
  onSearchChange: (value: string) => void;
  subjectFilter: string;
  onSubjectFilterChange: (value: string) => void;
  typeFilter: string;
  onTypeFilterChange: (value: string) => void;
  statusFilter: string;
  onStatusFilterChange: (value: string) => void;
  loading: boolean;
  resultCount: number;
}

export const QuestionBankFilters: React.FC<QuestionBankFiltersProps> = ({
  search,
  onSearchChange,
  subjectFilter,
  onSubjectFilterChange,
  typeFilter,
  onTypeFilterChange,
  statusFilter,
  onStatusFilterChange,
  loading,
  resultCount
}) => {
  return (
    <div className="flex flex-col md:flex-row items-center justify-between gap-space-md bg-surface-container-lowest p-space-md rounded-xl border border-outline-variant/30">
      <div className="flex items-center gap-space-sm w-full md:w-auto flex-wrap">
        <div className="relative flex-1 md:w-72">
          <span className="material-symbols-outlined absolute left-3 top-2.5 text-[18px] text-outline">
            search
          </span>
          <input
            type="text"
            value={search}
            onChange={(e) => onSearchChange(e.target.value)}
            placeholder="Tìm theo mã câu, nội dung..."
            className="w-full h-9 pl-9 pr-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
          />
        </div>

        <select
          value={subjectFilter}
          onChange={(e) => onSubjectFilterChange(e.target.value)}
          className="h-9 px-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40"
        >
          <option value="ALL">Tất cả môn học</option>
          {SUBJECTS.map((s) => (
            <option key={s.code} value={s.code}>
              {s.name}
            </option>
          ))}
        </select>

        <select
          value={typeFilter}
          onChange={(e) => onTypeFilterChange(e.target.value)}
          className="h-9 px-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40"
        >
          <option value="ALL">Tất cả dạng câu hỏi</option>
          <option value="TRUE_FALSE">Phần 1: Đúng / Sai</option>
          <option value="SINGLE_CHOICE">Phần 2: MCQ 4 lựa chọn</option>
          <option value="MATCHING">Phần 3: Ghép hợp</option>
          <option value="SHORT_ANSWER">Phần 4: Điền số / Trả lời ngắn</option>
        </select>

        <select
          value={statusFilter}
          onChange={(e) => onStatusFilterChange(e.target.value)}
          className="h-9 px-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40"
        >
          <option value="ALL">Tất cả trạng thái</option>
          <option value="APPROVED">Đã duyệt</option>
          <option value="PENDING_REVIEW">Chờ duyệt</option>
          <option value="DRAFT">Bản nháp</option>
        </select>
      </div>

      <div className="text-body-sm text-outline font-medium self-end md:self-center">
        {loading ? 'Đang tải...' : `Hiển thị: ${resultCount} câu hỏi`}
      </div>
    </div>
  );
};
