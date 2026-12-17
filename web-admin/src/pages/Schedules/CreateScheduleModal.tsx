import React from 'react';
import type { DeliveryMode, ExamItem, ResultReleasePolicy } from '../../types/exam';
import { ModalShell } from '../../components/common/ModalShell';

export interface CreateScheduleModalProps {
  isOpen: boolean;
  availableExams: ExamItem[];
  selectedExamId: number;
  windowCode: string;
  name: string;
  mode: DeliveryMode;
  startAt: string;
  endAt: string;
  gracePeriodMinutes: number;
  maxAttempts: number;
  resultPolicy: ResultReleasePolicy;
  submitting: boolean;
  formError: string | null;
  onClose: () => void;
  onExamChange: (examId: number) => void;
  onWindowCodeChange: (value: string) => void;
  onNameChange: (value: string) => void;
  onModeChange: (value: DeliveryMode) => void;
  onStartAtChange: (value: string) => void;
  onEndAtChange: (value: string) => void;
  onGracePeriodChange: (value: number) => void;
  onMaxAttemptsChange: (value: number) => void;
  onResultPolicyChange: (value: ResultReleasePolicy) => void;
  onSubmit: (e: React.FormEvent) => void;
}

export const CreateScheduleModal: React.FC<CreateScheduleModalProps> = ({
  isOpen,
  availableExams,
  selectedExamId,
  windowCode,
  name,
  mode,
  startAt,
  endAt,
  gracePeriodMinutes,
  maxAttempts,
  resultPolicy,
  submitting,
  formError,
  onClose,
  onExamChange,
  onWindowCodeChange,
  onNameChange,
  onModeChange,
  onStartAtChange,
  onEndAtChange,
  onGracePeriodChange,
  onMaxAttemptsChange,
  onResultPolicyChange,
  onSubmit
}) => {
  const header = (
    <div className="p-5 border-b border-outline-variant/20 flex justify-between items-center bg-surface-container-low/40">
      <h2 id="schedule-create-modal-title" className="font-headline-sm text-on-surface flex items-center gap-2">
        <span className="material-symbols-outlined text-primary">add_circle</span>
        Tạo Ca thi / Phòng thi mới
      </h2>
      <button
        type="button"
        onClick={onClose}
        disabled={submitting}
        aria-label="Đóng cửa sổ tạo ca thi"
        className="text-outline hover:text-on-surface transition disabled:opacity-50"
      >
        <span className="material-symbols-outlined">close</span>
      </button>
    </div>
  );

  return (
    <ModalShell
      isOpen={isOpen}
      onClose={onClose}
      disableClose={submitting}
      maxWidthClass="max-w-xl"
      panelClassName="border-outline-variant/30 shadow-xl animate-in fade-in zoom-in-95 duration-200"
      ariaLabelledBy="schedule-create-modal-title"
      header={header}
    >
      <form onSubmit={onSubmit} className="p-6 space-y-4">
        {formError && (
          <div
            role="alert"
            className="p-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-xs font-semibold"
          >
            {formError}
          </div>
        )}
        <div>
          <label className="font-label-md text-on-surface block mb-1">Đề thi áp dụng *</label>
          <select
            value={selectedExamId}
            onChange={(e) => onExamChange(Number(e.target.value))}
            className="w-full p-2.5 bg-surface-container-low border border-outline-variant/40 rounded-xl font-body-sm text-on-surface"
          >
            {availableExams.map((ex) => (
              <option key={ex.id} value={ex.id}>
                {ex.title} ({ex.examCode})
              </option>
            ))}
          </select>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label className="font-label-md text-on-surface block mb-1">Mã ca thi *</label>
            <input
              type="text"
              required
              value={windowCode}
              onChange={(e) => onWindowCodeChange(e.target.value)}
              className="w-full p-2.5 bg-surface-container-low border border-outline-variant/40 rounded-xl font-mono text-[13px] text-on-surface"
            />
          </div>
          <div>
            <label className="font-label-md text-on-surface block mb-1">Chế độ thi *</label>
            <select
              value={mode}
              onChange={(e) => onModeChange(e.target.value as DeliveryMode)}
              className="w-full p-2.5 bg-surface-container-low border border-outline-variant/40 rounded-xl font-body-sm text-on-surface"
            >
              <option value="SCHEDULED_MOCK">Thi thử theo lịch (SCHEDULED)</option>
              <option value="PRACTICE">Luyện tập tự do (PRACTICE)</option>
            </select>
          </div>
        </div>

        <div>
          <label className="font-label-md text-on-surface block mb-1">
            Tên hiển thị phòng thi *
          </label>
          <input
            type="text"
            required
            value={name}
            onChange={(e) => onNameChange(e.target.value)}
            className="w-full p-2.5 bg-surface-container-low border border-outline-variant/40 rounded-xl font-body-sm text-on-surface"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label className="font-label-md text-on-surface block mb-1">Thời gian mở ca *</label>
            <input
              type="datetime-local"
              required
              value={startAt}
              onChange={(e) => onStartAtChange(e.target.value)}
              className="w-full p-2.5 bg-surface-container-low border border-outline-variant/40 rounded-xl font-body-sm text-on-surface"
            />
          </div>
          <div>
            <label className="font-label-md text-on-surface block mb-1">
              Thời gian đóng ca *
            </label>
            <input
              type="datetime-local"
              required
              value={endAt}
              onChange={(e) => onEndAtChange(e.target.value)}
              className="w-full p-2.5 bg-surface-container-low border border-outline-variant/40 rounded-xl font-body-sm text-on-surface"
            />
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label className="font-label-md text-on-surface block mb-1">
              Bù giờ trễ tối đa (phút)
            </label>
            <input
              type="number"
              min={0}
              max={60}
              value={gracePeriodMinutes}
              onChange={(e) => onGracePeriodChange(Number(e.target.value))}
              className="w-full p-2.5 bg-surface-container-low border border-outline-variant/40 rounded-xl font-body-sm text-on-surface"
            />
          </div>
          <div>
            <label className="font-label-md text-on-surface block mb-1">Số lượt thi tối đa</label>
            <input
              type="number"
              min={1}
              max={10}
              value={maxAttempts}
              onChange={(e) => onMaxAttemptsChange(Number(e.target.value))}
              className="w-full p-2.5 bg-surface-container-low border border-outline-variant/40 rounded-xl font-body-sm text-on-surface"
            />
          </div>
        </div>

        <div>
          <label className="font-label-md text-on-surface block mb-1">
            Chính sách công bố kết quả
          </label>
          <select
            value={resultPolicy}
            onChange={(e) => onResultPolicyChange(e.target.value as ResultReleasePolicy)}
            className="w-full p-2.5 bg-surface-container-low border border-outline-variant/40 rounded-xl font-body-sm text-on-surface"
          >
            <option value="AFTER_WINDOW_FULL">
              Sau khi đóng ca thi (Đầy đủ đáp án & giải thích)
            </option>
            <option value="IMMEDIATE_FULL">Công bố ngay khi nộp bài (Đầy đủ)</option>
            <option value="AFTER_WINDOW_SCORE">Sau khi đóng ca thi (Chỉ hiển thị điểm số)</option>
            <option value="MANUAL">Chờ quản trị viên duyệt công bố thủ công</option>
          </select>
        </div>

        <div className="flex justify-end gap-3 pt-4 border-t border-outline-variant/20">
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="px-4 py-2 text-outline hover:text-on-surface font-label-md transition disabled:opacity-50"
          >
            Hủy bỏ
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="px-6 py-2 bg-primary text-on-primary hover:bg-primary/90 disabled:opacity-50 rounded-xl font-label-md font-semibold transition shadow-sm"
          >
            {submitting ? 'Đang lưu...' : 'Lưu ca thi'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};
